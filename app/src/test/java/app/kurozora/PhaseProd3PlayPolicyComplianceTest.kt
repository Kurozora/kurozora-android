package app.kurozora

import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.SettingsState
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.search.filters.SearchFilterSet
import app.kurozora.ui.screens.search.filters.ShowFilterDraft
import app.kurozora.ui.screens.search.filters.canShowNsfwFilter
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase Prod-3 Content Safety, UGC Moderation & Entitlement UX Verification Suite:
 * 1. `canShowNsfwFilter` gating & `SearchFilterSet.sanitizedForNsfwAccess`.
 * 2. Default `selectedTvRating` in `SettingsState`, `SettingsManager`, `SettingsViewModel`, and `KurozoraAppState`
 *    is `"PG-12 (Parental Guidance)"` (never `R18+`).
 * 3. `KurozoraAppState` premium prompt behavior on `selectTheme` & `selectAppIcon`:
 *    - When `!isSubscribed && !isPro && showPremiumPrompt`: opens subscription modal while allowing preview/selection.
 *    - When `isSubscribed` OR `isPro`: applies & persists the premium theme/icon without showing the modal.
 * 4. Settings search index exposes full Extras, Support Us, and Child Account entries cleanly.
 * 5. Static source verification across UGC-moderation, Auth legal, Welcome, and honest SignUpChild screens.
 * 6. 7-locale `strings.xml` 100% key and placeholder parity check.
 */
class PhaseProd3PlayPolicyComplianceTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun findMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun createUserWithEntitlements(
        isSubscribed: Boolean,
        isPro: Boolean,
    ): User {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }
        val base = kit.mockState!!.currentUser()
        return base.copy(
            id = "u-entitlement-test",
            attributes = base.attributes.copy(
                slug = "tester",
                username = "Tester",
                isSubscribed = isSubscribed,
                isPro = isPro,
            ),
        )
    }

    // -------------------------------------------------------------------------
    // 1. NSFW Filter Gating & Sanitization
    // -------------------------------------------------------------------------

    @Test
    fun canShowNsfwFilter_requiresAuthenticationAndExplicitR18Rating() {
        // Guests can NEVER see NSFW filter even if TV rating string were R18+
        assertFalse(canShowNsfwFilter(isAuthenticated = false, selectedTvRating = "PG-12 (Parental Guidance)"))
        assertFalse(canShowNsfwFilter(isAuthenticated = false, selectedTvRating = "R18+ (Allow All Titles)"))

        // Authenticated non-R18+ ratings must NOT show NSFW filter
        assertFalse(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = "G - All Ages"))
        assertFalse(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = "PG-12 (Parental Guidance)"))
        assertFalse(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = "R15+ (Violence & Profanity)"))
        assertFalse(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = "NR - Not Rated"))
        assertFalse(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = ""))

        // Authenticated + explicit R18+ rating unlocks NSFW filter
        assertTrue(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = "R18+ (Allow All Titles)"))
        assertTrue(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = "r18+"))
    }

    @Test
    fun searchFilterSet_sanitizesActiveNsfwOnlyWhenDisallowedWhilePreservingSafeOnly() {
        val nsfwOnly = SearchFilterSet(show = ShowFilterDraft(isNSFW = true))
        val sanitizedDisallowed = nsfwOnly.sanitizedForNsfwAccess(allowNsfwFilter = false)
        assertNull("NSFW Only must be cleared when disallowed", sanitizedDisallowed.show.isNSFW)

        val sanitizedAllowed = nsfwOnly.sanitizedForNsfwAccess(allowNsfwFilter = true)
        assertEquals(true, sanitizedAllowed.show.isNSFW)

        val safeOnly = SearchFilterSet(show = ShowFilterDraft(isNSFW = false))
        assertEquals(false, safeOnly.sanitizedForNsfwAccess(allowNsfwFilter = false).show.isNSFW)
    }

    // -------------------------------------------------------------------------
    // 2. Default TV Rating is Safe PG-12 (Not R18+)
    // -------------------------------------------------------------------------

    @Test
    fun defaultTvRating_isPg12AcrossSettingsStateSettingsManagerViewModelAndAppState() {
        val expectedDefault = "PG-12 (Parental Guidance)"
        assertEquals(expectedDefault, SettingsManager.DEFAULT_TV_RATING)
        assertEquals(expectedDefault, SettingsState().selectedTvRating)

        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        assertEquals(expectedDefault, settingsManager.getPreferredTvRating())

        val vm = mainDispatcherRule.track(SettingsViewModel(KurozoraKit.mock { latencyMs = 0L }, settingsManager = settingsManager))
        assertEquals(expectedDefault, vm.state.value.selectedTvRating)

        val appState = KurozoraAppState(settingsManager = settingsManager)
        assertEquals(expectedDefault, appState.preferredTvRating)
        assertFalse(canShowNsfwFilter(isAuthenticated = true, selectedTvRating = appState.preferredTvRating))
    }

    // -------------------------------------------------------------------------
    // 3. Premium Theme & App Icon Prompt Behavior
    // -------------------------------------------------------------------------

    @Test
    fun selectThemeAndAppIcon_promptNonEntitledUsersWhileAllowingPreview() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val freeUser = createUserWithEntitlements(isSubscribed = false, isPro = false)
        val appState = KurozoraAppState(settingsManager = settingsManager)
        appState.applyAuthenticatedUser(freeUser, "token-free")

        val premiumTheme = KurozoraThemes.Sakura
        val premiumIcon = UiCatalogData.appIcons.first { it.isPremium }
        assertTrue("Expected Sakura to be premium", premiumTheme.isPremium)
        assertTrue("Expected selected test icon to be premium", premiumIcon.isPremium)

        // Selecting a premium theme without entitlement opens the Kurozora+ modal with Tip Jar option
        appState.selectTheme(premiumTheme, showPremiumPrompt = true)
        assertNotNull("Expected subscription modal for premium theme", appState.activeSubscriptionSheet)
        assertTrue("Expected Tip Jar option enabled for theme sheet", appState.activeSubscriptionSheet!!.tipJarEnabled)
        assertEquals(premiumTheme.id, appState.currentTheme.id)

        // Dismiss and try premium app icon -> opens the Kurozora+ modal
        appState.activeSubscriptionSheet = null
        appState.selectAppIcon(premiumIcon, showPremiumPrompt = true)
        assertNotNull("Expected subscription modal for premium icon", appState.activeSubscriptionSheet)
        assertEquals(premiumIcon.id, appState.selectedAppIcon.id)
    }

    @Test
    fun selectThemeAndAppIcon_applyAndPersistWhenUserIsSubscribedOrPro() {
        val premiumTheme = KurozoraThemes.Sakura
        val premiumIcon = UiCatalogData.appIcons.first { it.isPremium }

        // Case A: Kurozora+ subscriber
        run {
            val store = InMemoryKeyValueStore()
            val settingsManager = SettingsManager(store)
            val appState = KurozoraAppState(settingsManager = settingsManager)
            appState.applyAuthenticatedUser(
                createUserWithEntitlements(isSubscribed = true, isPro = false),
                "token-plus",
            )
            appState.selectTheme(premiumTheme, showPremiumPrompt = true)
            assertNull("Subscribed user should not see paywall modal for theme", appState.activeSubscriptionSheet)
            assertEquals(premiumTheme.id, appState.currentTheme.id)
            assertEquals(premiumTheme.id, settingsManager.getSelectedThemeId())

            appState.selectAppIcon(premiumIcon, showPremiumPrompt = true)
            assertNull("Subscribed user should not see paywall modal for icon", appState.activeSubscriptionSheet)
            assertEquals(premiumIcon.id, appState.selectedAppIcon.id)
            assertEquals(premiumIcon.id, settingsManager.getSelectedAppIconName())
        }

        // Case B: Kurozora Pro user
        run {
            val store = InMemoryKeyValueStore()
            val settingsManager = SettingsManager(store)
            val appState = KurozoraAppState(settingsManager = settingsManager)
            appState.applyAuthenticatedUser(
                createUserWithEntitlements(isSubscribed = false, isPro = true),
                "token-pro",
            )
            appState.selectTheme(premiumTheme, showPremiumPrompt = true)
            assertNull("Pro user should not see paywall modal for theme", appState.activeSubscriptionSheet)
            assertEquals(premiumTheme.id, appState.currentTheme.id)
            assertEquals(premiumTheme.id, settingsManager.getSelectedThemeId())

            appState.selectAppIcon(premiumIcon, showPremiumPrompt = true)
            assertNull("Pro user should not see paywall modal for icon", appState.activeSubscriptionSheet)
            assertEquals(premiumIcon.id, appState.selectedAppIcon.id)
            assertEquals(premiumIcon.id, settingsManager.getSelectedAppIconName())
        }
    }

    // -------------------------------------------------------------------------
    // 4. Settings Search Index Completeness
    // -------------------------------------------------------------------------

    @Test
    fun settingsSearchIndex_exposesFullExtrasSupportAndChildAccountEntries() {
        val index = buildSettingsSearchIndex(isAuthenticated = true)
        val keys = index.map { it.key }.toSet()

        listOf(
            SettingsPrefKeys.EXTRAS_KUROZORA_PLUS,
            SettingsPrefKeys.EXTRAS_TIP_JAR,
            SettingsPrefKeys.EXTRAS_STICKERS,
            SettingsPrefKeys.EXTRAS_PATREON,
            SettingsPrefKeys.EXTRAS_KOFI,
            SettingsPrefKeys.EXTRAS_OPEN_COLLECTIVE,
            SettingsPrefKeys.EXTRAS_PAYPAL,
            SettingsPrefKeys.ACCOUNT_CHILD,
        ).forEach { expectedKey ->
            assertTrue("Settings search index must expose $expectedKey", expectedKey in keys)
        }
    }

    // -------------------------------------------------------------------------
    // 5. Static Source Audit: Real UGC Moderation, Auth Legal & Honest Screens
    // -------------------------------------------------------------------------

    @Test
    fun sourceAudit_confirmsRealUgcModerationAuthLegalAndNoPlayFlavorRemnants() {
        val javaRoot = File(findMainRoot(), "java")

        val profileSource = File(javaRoot, "app/kurozora/ui/screens/profile/ProfileScreen.kt").readText()
        assertFalse("ProfileScreen must not contain fake 'Flagged post #' stub", profileSource.contains("Flagged post #"))
        assertTrue("ProfileScreen must wire real ReportReviewModal", profileSource.contains("ReportReviewModal("))
        assertTrue("ProfileScreen must wire Report User via support@kurozora.app", profileSource.contains("support@kurozora.app"))
        assertTrue("ProfileScreen must wire BlockUserConfirmationDialog", profileSource.contains("BlockUserConfirmationDialog("))

        val welcomeSource = File(javaRoot, "app/kurozora/ui/screens/welcome/WelcomeScreen.kt").readText()
        assertFalse("WelcomeScreen must not claim Apple MusicKit full tracks on Android", welcomeSource.contains("Apple MusicKit"))

        val plusSource = File(javaRoot, "app/kurozora/ui/screens/subscription/KurozoraPlusScreen.kt").readText()
        assertFalse("KurozoraPlusScreen must not gate on IS_PLAY_STORE_BUILD", plusSource.contains("IS_PLAY_STORE_BUILD"))

        val tipSource = File(javaRoot, "app/kurozora/ui/screens/subscription/TipJarScreen.kt").readText()
        assertFalse("TipJarScreen must not gate on IS_PLAY_STORE_BUILD", tipSource.contains("IS_PLAY_STORE_BUILD"))

        val subScreensSource = File(javaRoot, "app/kurozora/ui/screens/profile/settings/SettingsSubScreens.kt").readText()
        assertFalse("SettingsSubScreens must not gate on IS_PLAY_STORE_BUILD", subScreensSource.contains("IS_PLAY_STORE_BUILD"))

        val shellSource = File(javaRoot, "app/kurozora/ui/components/KurozoraShell.kt").readText()
        assertFalse("KurozoraShell must not gate on IS_PLAY_STORE_BUILD", shellSource.contains("IS_PLAY_STORE_BUILD"))

        val authSource = File(javaRoot, "app/kurozora/ui/screens/auth/AuthScreen.kt").readText()
        assertTrue("AuthScreen Sign-Up must link to /legal/terms-of-use", authSource.contains("/legal/terms-of-use"))
        assertTrue("AuthScreen Sign-Up must link to /legal/privacy-policy", authSource.contains("/legal/privacy-policy"))
        assertTrue("AuthScreen Sign-Up must render auth_signup_legal_notice", authSource.contains("R.string.auth_signup_legal_notice"))

        val childSource = File(javaRoot, "app/kurozora/ui/screens/auth/SignUpChildScreen.kt").readText()
        assertFalse("SignUpChildScreen must not collect fake child credentials via AuthInputField", childSource.contains("AuthInputField"))
        assertFalse("SignUpChildScreen must not gate on IS_PLAY_STORE_BUILD", childSource.contains("IS_PLAY_STORE_BUILD"))
        assertTrue("SignUpChildScreen must direct users to https://kurozora.app/sign-up/child", childSource.contains("https://kurozora.app/sign-up/child"))

        val feedCardSource = File(javaRoot, "app/kurozora/ui/components/cards/FeedMessageCard.kt").readText()
        assertTrue("FeedMessageCard must expose onBlockUser callback", feedCardSource.contains("onBlockUser"))
        assertTrue("FeedMessageCard must render profile_block_user menu item", feedCardSource.contains("R.string.profile_block_user"))

        val reviewCardSource = File(javaRoot, "app/kurozora/ui/components/cards/ReviewCard.kt").readText()
        assertTrue("ReviewCard must expose onBlockUser callback", reviewCardSource.contains("onBlockUser"))
        assertTrue("ReviewCard must render profile_block_user menu item", reviewCardSource.contains("R.string.profile_block_user"))
    }

    // -------------------------------------------------------------------------
    // 7. Full 7-Locale strings.xml Key & Placeholder Parity
    // -------------------------------------------------------------------------

    @Test
    fun allSevenLocales_maintain100PercentStringKeyAndPlaceholderParity() {
        val resRoot = File(findMainRoot(), "res")
        val localeDirs = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val parsed = linkedMapOf<String, Map<String, String>>()

        localeDirs.forEach { dir ->
            val xmlFile = File(resRoot, "$dir/strings.xml")
            assertTrue("Missing ${xmlFile.path}", xmlFile.exists())
            val document = docBuilder.parse(xmlFile)
            document.documentElement.normalize()
            val nodes = document.getElementsByTagName("string")
            val entries = linkedMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val element = nodes.item(i) as Element
                val key = element.getAttribute("name").trim()
                val value = element.textContent.orEmpty().trim()
                assertFalse("Duplicate key '$key' in $dir/strings.xml", entries.containsKey(key))
                assertTrue("Blank value for '$key' in $dir/strings.xml", value.isNotEmpty())
                entries[key] = value
            }
            parsed[dir] = entries
        }

        val placeholderRegex = Regex("""%\d+\$[sd]""")
        val englishMap = parsed["values"]!!

        localeDirs.forEach { dir ->
            val localeMap = parsed[dir]!!
            assertEquals("Missing keys in $dir", emptySet<String>(), englishMap.keys - localeMap.keys)
            assertEquals("Extra keys in $dir", emptySet<String>(), localeMap.keys - englishMap.keys)
            englishMap.forEach { (key, enValue) ->
                val enPlaceholders = placeholderRegex.findAll(enValue).map { it.value }.toSet()
                val locPlaceholders = placeholderRegex.findAll(localeMap[key]!!).map { it.value }.toSet()
                assertEquals("Placeholder mismatch for '$key' in $dir", enPlaceholders, locPlaceholders)
            }
        }
    }
}
