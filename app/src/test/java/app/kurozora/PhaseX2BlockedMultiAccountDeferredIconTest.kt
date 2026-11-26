package app.kurozora

import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.screens.profile.settings.BlockedAccountsViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.profile.settings.decodeSavedAccountUser
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserIdentity
import kurozorakit.data.models.user.UserIdentityResponse
import kurozorakit.data.models.user.UserResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.xml.parsers.DocumentBuilderFactory

class PhaseX2BlockedMultiAccountDeferredIconTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @After
    fun tearDown() {
        AndroidAppIconManager.clearPendingLauncherIcon()
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    // -------------------------------------------------------------------------
    // 1. BlockedAccountsViewModel: Page 1, Page 2 Pagination, Search & Unblock Rollback
    // -------------------------------------------------------------------------

    @Test
    fun blockedAccountsViewModel_paginatesFiltersAndRollsBackFailedUnblock() = runBlocking {
        val failUnblock = AtomicBoolean(true)
        val blockedCalls = AtomicInteger(0)

        val user1 = User(
            id = "901",
            type = "users",
            href = "/v1/users/901",
            attributes = User.Attributes(slug = "alpha_spam", username = "AlphaSpammer", biography = "First blocked"),
        )
        val user2 = User(
            id = "902",
            type = "users",
            href = "/v1/users/902",
            attributes = User.Attributes(slug = "beta_troll", username = "BetaTroll", biography = "Second blocked"),
        )
        val user3 = User(
            id = "903",
            type = "users",
            href = "/v1/users/903",
            attributes = User.Attributes(slug = "gamma_bot", username = "GammaBot", biography = "Third blocked"),
        )
        val usersById = mapOf("901" to user1, "902" to user2, "903" to user3)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/blocked") { ctx, _ ->
                val callNum = blockedCalls.incrementAndGet()
                val isPage2 = ctx.queryParameters["cursor"] == "page2" || callNum >= 2
                if (!isPage2) {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserIdentityResponse(
                                data = listOf(
                                    UserIdentity(id = "901", type = "users", href = "/v1/users/901"),
                                    UserIdentity(id = "902", type = "users", href = "/v1/users/902"),
                                ),
                                next = "/v1/me/blocked?cursor=page2",
                            )
                        )
                    )
                } else {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserIdentityResponse(
                                data = listOf(
                                    UserIdentity(id = "903", type = "users", href = "/v1/users/903"),
                                ),
                                next = null,
                            )
                        )
                    )
                }
            }
            onRoute("users/902/block") { _, _ ->
                if (failUnblock.get()) {
                    MockRouteResponse(
                        500,
                        """{"errors":[{"id":"500","status":"500","title":"Server Error","detail":"Unable to unblock user."}]}"""
                    )
                } else {
                    MockRouteResponse(200, """{"data":{"isBlocked":false}}""")
                }
            }
            onRoute("users") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(UserResponse(data = usersById.values.toList(), next = null))
                )
            }
        }

        val vm = BlockedAccountsViewModel(kit, ItemBatchFetcher(kit))
        try {
            // Page 1 load
            vm.loadBlockedUsers(forceRefresh = true)
            awaitUntil { !vm.state.value.paged.isLoading && vm.state.value.paged.items.size == 2 }
            assertEquals(listOf("901", "902"), vm.state.value.paged.items.map { it.id })
            assertTrue(vm.state.value.paged.hasMore)

            // Page 2 loadMore appends without wiping Page 1
            vm.loadMore()
            awaitUntil { !vm.state.value.paged.isLoadingMore && vm.state.value.paged.items.size == 3 }
            assertEquals(listOf("901", "902", "903"), vm.state.value.paged.items.map { it.id })
            assertFalse(vm.state.value.paged.hasMore)

            // Search filtering by username and slug
            vm.updateSearchQuery("gamma_bot")
            assertEquals(listOf("903"), vm.state.value.filteredUsers.map { it.id })
            vm.updateSearchQuery("Alpha")
            assertEquals(listOf("901"), vm.state.value.filteredUsers.map { it.id })
            vm.updateSearchQuery("")
            assertEquals(3, vm.state.value.filteredUsers.size)

            // Failing unblock rolls back cleanly & surfaces error
            vm.unblockUser("902")
            awaitUntil { vm.state.value.unblockingUserIds.isEmpty() && vm.state.value.actionError != null }
            assertEquals(listOf("901", "902", "903"), vm.state.value.paged.items.map { it.id })
            assertNotNull(vm.state.value.actionError)

            // Succeeding unblock commits removal
            failUnblock.set(false)
            vm.unblockUser("902")
            awaitUntil { vm.state.value.unblockingUserIds.isEmpty() && vm.state.value.paged.items.size == 2 }
            assertEquals(listOf("901", "903"), vm.state.value.paged.items.map { it.id })
            assertNull(vm.state.value.actionError)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    // -------------------------------------------------------------------------
    // 2. Deferred Launcher Icon Scheduling & KurozoraAppState Integration
    // -------------------------------------------------------------------------

    @Test
    fun deferredLauncherIcon_schedulesAndClearsWithoutForegroundKill() {
        AndroidAppIconManager.clearPendingLauncherIcon()
        val allIds = UiCatalogData.appIcons.map { it.id }

        assertNull(AndroidAppIconManager.getPendingLauncherIconId())
        assertFalse(AndroidAppIconManager.hasPendingLauncherIconChange())

        // Invalid icon ID rejected
        assertFalse(AndroidAppIconManager.scheduleLauncherIconChange("nonexistent_icon", allIds))
        assertFalse(AndroidAppIconManager.hasPendingLauncherIconChange())

        // Valid icon ID scheduled cleanly
        assertTrue(AndroidAppIconManager.scheduleLauncherIconChange("sakura", allIds))
        assertEquals("sakura", AndroidAppIconManager.getPendingLauncherIconId())
        assertTrue(AndroidAppIconManager.hasPendingLauncherIconChange())

        // Clear resets pending state
        AndroidAppIconManager.clearPendingLauncherIcon()
        assertNull(AndroidAppIconManager.getPendingLauncherIconId())
        assertFalse(AndroidAppIconManager.hasPendingLauncherIconChange())

        // KurozoraAppState.selectAppIcon updates in-app icon immediately and schedules deferred swap
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val appState = KurozoraAppState(settingsManager = settingsManager)
        val targetIcon = UiCatalogData.appIcons.first { it.id == "sakura" }

        appState.selectAppIcon(targetIcon, showPremiumPrompt = false, context = null, applyImmediately = false)
        assertEquals("sakura", appState.selectedAppIcon.id)
        assertEquals("sakura", settingsManager.getSelectedAppIconName())
        assertEquals("sakura", appState.pendingLauncherIconId)
        assertEquals("sakura", AndroidAppIconManager.getPendingLauncherIconId())

        // Syncing after external background clear clears reactive Compose state
        AndroidAppIconManager.clearPendingLauncherIcon()
        appState.syncPendingLauncherIconState()
        assertNull(appState.pendingLauncherIconId)
    }

    @Test
    fun blockedRoutes_areAuthGatedForGuestsAndAccessibleWhenSignedIn() {
        val guestState = KurozoraAppState(initialAuthenticated = false)
        listOf("/profile/settings/blocked", "/settings/blocked").forEach { route ->
            guestState.activeAlert = null
            guestState.navigate(route)
            assertEquals("Guest must redirect to /sign-in for $route", "/sign-in", guestState.currentRoute)
            assertNotNull("Expected auth-gate alert for $route", guestState.activeAlert)
        }

        val authState = KurozoraAppState(initialAuthenticated = true)
        authState.navigate("/profile/settings/blocked")
        assertEquals("/profile/settings/blocked", authState.currentRoute)
        authState.navigate("/settings/blocked")
        assertEquals("/settings/blocked", authState.currentRoute)
    }

    // -------------------------------------------------------------------------
    // 3. decodeSavedAccountUser & SettingsViewModel AccountManager Sync
    // -------------------------------------------------------------------------

    @Test
    fun decodeSavedAccountUser_extractsBannerAvatarBadgesAndHandlesMalformedJsonSafely() {
        val sampleUser = User(
            id = "42",
            type = "users",
            href = "/v1/users/42",
            attributes = User.Attributes(
                slug = "luffy_d",
                username = "Monkey D. Luffy",
                biography = "King of the Pirates",
                profile = Media(url = "https://cdn.kurozora.app/users/42/avatar.png"),
                banner = Media(url = "https://cdn.kurozora.app/users/42/banner.png"),
                isVerified = true,
                isDeveloper = true,
            ),
        )
        val encoded = json.encodeToString(sampleUser)
        val account = AccountUser(
            id = "42",
            token = "tok-42",
            username = "Monkey D. Luffy",
            profileUrl = "https://cdn.kurozora.app/users/42/avatar.png",
            userJson = encoded,
        )

        val decoded = decodeSavedAccountUser(account.userJson)
        assertNotNull(decoded)
        assertEquals("42", decoded!!.id)
        assertEquals("Monkey D. Luffy", decoded.attributes.username)
        assertEquals("luffy_d", decoded.attributes.slug)
        assertEquals("https://cdn.kurozora.app/users/42/avatar.png", decoded.attributes.profile?.url)
        assertEquals("https://cdn.kurozora.app/users/42/banner.png", decoded.attributes.banner?.url)
        assertTrue(decoded.attributes.isVerified)
        assertTrue(decoded.attributes.isDeveloper)

        // Blank & malformed JSON return null cleanly without throwing
        assertNull(decodeSavedAccountUser(""))
        assertNull(decodeSavedAccountUser("   "))
        assertNull(decodeSavedAccountUser("{not-valid-json"))
    }

    @Test
    fun settingsViewModel_syncsFreshProfileBannerAndAvatarIntoAccountManager() = runBlocking {
        val freshUser = User(
            id = "77",
            type = "users",
            href = "/v1/users/77",
            attributes = User.Attributes(
                slug = "zoro",
                username = "Roronoa Zoro",
                biography = "Three-Sword Style",
                profile = Media(url = "https://cdn.kurozora.app/users/77/new_avatar.png"),
                banner = Media(url = "https://cdn.kurozora.app/users/77/new_banner.png"),
            ),
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(UserResponse(data = listOf(freshUser), next = null))
                )
            }
        }

        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)
        accountManager.addAccount(AccountUser(id = "77", token = "tok-77", username = "ZoroOld", userJson = ""))

        val vm = SettingsViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            settingsManager = settingsManager,
            itemBatchFetcher = ItemBatchFetcher(kit),
        )
        try {
            vm.fetchAccountSettings()
            awaitUntil { !vm.state.value.isLoading && vm.state.value.bannerImageUrl != null }

            val updatedSaved = accountManager.getAllAccounts().first { it.id == "77" }
            val decoded = decodeSavedAccountUser(updatedSaved.userJson)
            assertNotNull(decoded)
            assertEquals("Roronoa Zoro", decoded!!.attributes.username)
            assertEquals("https://cdn.kurozora.app/users/77/new_banner.png", decoded.attributes.banner?.url)
            assertEquals("https://cdn.kurozora.app/users/77/new_avatar.png", decoded.attributes.profile?.url)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    // -------------------------------------------------------------------------
    // 4. Static Wiring & 7-Locale String Parity Verification
    // -------------------------------------------------------------------------

    @Test
    fun staticWiring_verifiesBlockedScreenRoutingMultiAccountCarouselAndDeferredLifecycleFlush() {
        val javaRoot = File(findMainDir(), "java/app/kurozora")

        // SettingsScreen routes to /profile/settings/blocked and does NOT open BlockedAccountsDialog
        val settingsScreen = File(javaRoot, "ui/screens/profile/settings/SettingsScreen.kt").readText()
        assertTrue(
            "SettingsScreen must navigate to /profile/settings/blocked",
            settingsScreen.contains("""appState.navigate("/profile/settings/blocked")"""),
        )
        assertFalse(
            "SettingsScreen must not invoke BlockedAccountsDialog",
            settingsScreen.contains("BlockedAccountsDialog("),
        )

        // KurozoraRouter maps /profile/settings/blocked & /settings/blocked -> BlockedAccountsScreen
        val router = File(javaRoot, "ui/navigation/KurozoraRouter.kt").readText()
        assertTrue(router.contains("BlockedAccountsScreen(appState = appState)"))
        assertTrue(router.contains(""""blocked""""))

        // KurozoraApplication flushes applyPendingLauncherIcon on background exit (startedActivities == 0)
        val application = File(javaRoot, "KurozoraApplication.kt").readText()
        assertTrue(application.contains("registerActivityLifecycleCallbacks"))
        assertTrue(application.contains("startedActivities == 0"))
        assertTrue(application.contains("AndroidAppIconManager.applyPendingLauncherIcon(applicationContext)"))

        // SettingsSubScreens implements AccountMultiCardCarousel with uniform 214.dp height, Switch & Add Account
        val subScreens = File(javaRoot, "ui/screens/profile/settings/SettingsSubScreens.kt").readText()
        assertTrue(subScreens.contains("private fun AccountMultiCardCarousel("))
        assertTrue(subScreens.contains("val cardHeight = 214.dp"))
        assertTrue(subScreens.contains("R.string.settings_account_switch_btn"))
        assertTrue(subScreens.contains("R.string.settings_add_account"))
        assertTrue(subScreens.contains("R.string.settings_add_account_card_desc"))

        // AppIconPickerContent shows deferred notice and Apply Now warning dialog
        val iconPicker = File(javaRoot, "ui/screens/profile/settings/AppIconPickerContent.kt").readText()
        assertTrue(iconPicker.contains("R.string.app_icons_deferred_notice"))
        assertTrue(iconPicker.contains("R.string.app_icons_apply_now"))
        assertTrue(iconPicker.contains("R.string.app_icons_apply_now_warning"))
        assertTrue(iconPicker.contains("appState.applyPendingLauncherIconNow(context)"))

        // Verify all 11 new Phase X-2 string keys exist across all 7 locales
        val requiredKeys = listOf(
            "blocked_accounts_search_placeholder",
            "blocked_accounts_empty_title",
            "blocked_accounts_empty_desc",
            "settings_account_active_badge",
            "settings_account_switch_btn",
            "settings_add_account",
            "settings_add_account_card_desc",
            "app_icons_deferred_notice",
            "app_icons_apply_now",
            "app_icons_apply_now_title",
            "app_icons_apply_now_warning",
        )
        val resRoot = File(findMainDir(), "res")
        val locales = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        locales.forEach { localeDir ->
            val xmlFile = File(resRoot, "$localeDir/strings.xml")
            val doc = docBuilder.parse(xmlFile)
            val nodes = doc.getElementsByTagName("string")
            val keys = buildSet {
                for (i in 0 until nodes.length) {
                    add((nodes.item(i) as Element).getAttribute("name").trim())
                }
            }
            requiredKeys.forEach { key ->
                assertTrue("Missing key '$key' in $localeDir/strings.xml", key in keys)
            }
        }
    }
}
