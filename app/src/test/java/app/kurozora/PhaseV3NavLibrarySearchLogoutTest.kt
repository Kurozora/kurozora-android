package app.kurozora

import app.kurozora.ui.components.BottomBarNavItems
import app.kurozora.ui.components.PrimaryNavItems
import app.kurozora.ui.components.TabletTopbarNavItems
import app.kurozora.ui.state.KurozoraAppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase V-3 unit tests verifying:
 * 1. Bottom Navigation Bar exact order (`Explore, Library, Search, Feed, Schedule`).
 * 2. Leaderboard removed from `PrimaryNavItems` & `TabletTopbarNavItems` while still linked from
 *    `ProfileScreen` Reputation stat -> `/leaderboards` and routed in `KurozoraRouter`.
 * 3. Global Logout confirmation state flow (`requestSignOut`, `dismissSignOutConfirm`, `signOut`)
 *    and all 3 interactive sign-out UI entry points delegating to `requestSignOut()`.
 * 4. Localization parity of `sign_out_confirm_title` & `sign_out_confirm_message` across all 7 locales.
 * 5. Static source verification for `AboutScreen` / `LogoHeader` (`R.drawable.kurozora_logo`),
 *    `LibraryScreen` Favorites & Reminders shortcuts, `SearchScreen` browse cleanup, and
 *    `ItemListScreen` `GameCard` list grid (`gameListGridColumns` + `MediaCardViewMode.List`).
 */
class PhaseV3NavLibrarySearchLogoutTest {

    private fun srcMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun javaRoot(): File = File(srcMainRoot(), "java")

    private fun resRoot(): File = File(srcMainRoot(), "res")

    @Test
    fun bottomBarNavItemsMatchExactPhaseV3Order() {
        assertEquals(
            listOf(
                "Explore" to "/",
                "Library" to "/library",
                "Search" to "/search",
                "Feed" to "/feed",
                "Schedule" to "/schedule",
            ),
            BottomBarNavItems.map { it.label to it.route }
        )
    }

    @Test
    fun leaderboardRemovedFromNavigationMenusButRemainsRoutableFromProfile() {
        assertFalse(
            "PrimaryNavItems must not include Leaderboard",
            PrimaryNavItems.any { it.label == "Leaderboard" || it.route.startsWith("/leaderboard") }
        )
        assertFalse(
            "TabletTopbarNavItems must not include Leaderboard",
            TabletTopbarNavItems.any { it.label == "Leaderboard" || it.route.startsWith("/leaderboard") }
        )

        val profileText = File(javaRoot(), "app/kurozora/ui/screens/profile/ProfileScreen.kt").readText()
        assertTrue(
            "ProfileScreen Reputation stat must continue linking to /leaderboards",
            profileText.contains("\"/leaderboards\"")
        )

        val routerText = File(javaRoot(), "app/kurozora/ui/navigation/KurozoraRouter.kt").readText()
        assertTrue(
            "KurozoraRouter must keep routing /leaderboard and /leaderboards",
            routerText.contains("segments[0] == \"leaderboard\" || segments[0] == \"leaderboards\"")
        )
    }

    @Test
    fun requestSignOutOpensConfirmationWithoutImmediateLogoutAndCanDismissOrConfirm() {
        val state = KurozoraAppState(initialAuthenticated = true)
        assertTrue(state.isAuthenticated)
        assertFalse(state.isSignOutConfirmOpen)

        state.requestSignOut()
        assertTrue("requestSignOut must open confirmation dialog", state.isSignOutConfirmOpen)
        assertTrue("requestSignOut must not sign out before user confirms", state.isAuthenticated)

        state.dismissSignOutConfirm()
        assertFalse("dismissSignOutConfirm must close confirmation dialog", state.isSignOutConfirmOpen)
        assertTrue("dismissSignOutConfirm must preserve authenticated session", state.isAuthenticated)

        state.requestSignOut()
        assertTrue(state.isSignOutConfirmOpen)
        state.signOut()
        assertFalse("signOut must clear confirmation dialog", state.isSignOutConfirmOpen)
        assertFalse("signOut must immediately sign out", state.isAuthenticated)
        assertEquals("/", state.currentRoute)
    }

    @Test
    fun signOutConfirmationStringsExistAcrossAllSevenLocales() {
        val localeDirs = listOf(
            "values",
            "values-tr",
            "values-ja",
            "values-es",
            "values-de",
            "values-fr",
            "values-ar",
        )
        localeDirs.forEach { dir ->
            val xml = File(resRoot(), "$dir/strings.xml").readText()
            assertTrue(
                "$dir/strings.xml must contain sign_out_confirm_title",
                xml.contains("""name="sign_out_confirm_title"""")
            )
            assertTrue(
                "$dir/strings.xml must contain sign_out_confirm_message",
                xml.contains("""name="sign_out_confirm_message"""")
            )
        }
    }

    @Test
    fun aboutLogoHeaderUsesStaticKurozoraLogoDrawable() {
        val widgetsText = File(javaRoot(), "app/kurozora/ui/screens/settings/components/PreferenceWidgets.kt").readText()
        val logoHeaderSection = widgetsText
            .substringAfter("fun LogoHeader(")
            .substringBefore("fun StorageInfoBar(")
        assertTrue(
            "LogoHeader must render static R.drawable.kurozora_logo",
            logoHeaderSection.contains("painterResource(R.drawable.kurozora_logo)")
        )
        assertFalse(
            "LogoHeader must not render dynamic KurozoraAppIconSquircle",
            logoHeaderSection.contains("KurozoraAppIconSquircle")
        )

        val aboutText = File(javaRoot(), "app/kurozora/ui/screens/profile/settings/AboutScreen.kt").readText()
        assertTrue("AboutScreen must invoke LogoHeader()", aboutText.contains("LogoHeader()"))
        assertFalse(
            "AboutScreen must not pass dynamic selectedAppIcon to LogoHeader",
            aboutText.contains("LogoHeader(appIcon")
        )
    }

    @Test
    fun libraryScreenHeaderIncludesFavoritesAndRemindersShortcuts() {
        val text = File(javaRoot(), "app/kurozora/ui/screens/library/LibraryScreen.kt").readText()
        val headerSection = text
            .substringAfter("""key = "library_header"""")
            .substringBefore("// Media Kind Switcher")
        assertTrue(
            "Library title must ellipsize with weight(1f)",
            headerSection.contains("Modifier.weight(1f)") && headerSection.contains("TextOverflow.Ellipsis")
        )
        assertTrue(
            "Library header must navigate to /favorites via FavoriteBorder icon",
            headerSection.contains("Icons.Outlined.FavoriteBorder") && headerSection.contains("""appState.navigate("/favorites")""")
        )
        assertTrue(
            "Library header must navigate to /reminders via Notifications icon",
            headerSection.contains("Icons.Outlined.Notifications") && headerSection.contains("""appState.navigate("/reminders")""")
        )
    }

    @Test
    fun searchScreenBrowseCleanupRemovesScheduleCardAndQuickChartSeasonButtons() {
        val text = File(javaRoot(), "app/kurozora/ui/screens/search/SearchScreen.kt").readText()
        val browseGridSection = text
            .substringAfter("private val BrowseCategoriesGrid = listOf(")
            .substringBefore("@Composable\nprivate fun BrowseCategoryCard(")
        assertFalse(
            "BrowseCategoriesGrid must not contain Schedule / browse_schedule",
            browseGridSection.contains("browse_schedule") || browseGridSection.contains("""BrowseCategoryItem("Schedule"""")
        )
        assertEquals(
            "BrowseCategoriesGrid must contain 8 balanced cards (4x2)",
            8,
            Regex("""BrowseCategoryItem\(""").findAll(browseGridSection).count()
        )

        val emptyDiscoverySection = text
            .substringAfter("private fun SearchEmptyDiscoveryContent(")
            .substringBefore("private data class BrowseCategoryItem(")
        assertFalse(
            "SearchEmptyDiscoveryContent must not show Top Charts button",
            emptyDiscoverySection.contains(""""Top Charts"""")
        )
        assertFalse(
            "SearchEmptyDiscoveryContent must not show Air Season button",
            emptyDiscoverySection.contains(""""Air Season"""")
        )
    }

    @Test
    fun itemListScreenRendersGamesWithResponsiveListGridAndListMode() {
        val text = File(javaRoot(), "app/kurozora/ui/screens/list/ItemListScreen.kt").readText()
        assertTrue(
            "ItemListScreen must default ItemType.Game to MediaCardViewMode.List",
            text.contains("if (state.itemType == ItemType.Game) MediaCardViewMode.List else MediaCardViewMode.Big")
        )
        assertTrue(
            "ItemListScreen must use gameListGridColumns for ItemType.Game in List mode",
            text.contains("ItemType.Game -> GridCells.Fixed(") && text.contains("gameListGridColumns(maxWidth.value)")
        )

        val renderSection = text.substringAfter("private fun RenderItemListEntry(")
        val gameBranch = renderSection.substringAfter("is Game ->").substringBefore("is RelatedGame ->")
        val relatedGameBranch = renderSection.substringAfter("is RelatedGame ->").substringBefore("is Episode ->")
        assertTrue(
            "RenderItemListEntry must default Game mediaViewMode to MediaCardViewMode.List",
            renderSection.contains("mediaViewMode: MediaCardViewMode = if (itemType == ItemType.Game) MediaCardViewMode.List else MediaCardViewMode.Big")
        )
        assertTrue("Game entry must pass resolvedMediaViewMode", gameBranch.contains("viewMode = resolvedMediaViewMode"))
        assertTrue("RelatedGame entry must pass resolvedMediaViewMode", relatedGameBranch.contains("viewMode = resolvedMediaViewMode"))

        val shimmerBranch = renderSection.substringAfter("when (itemType) {").substringBefore("} else {")
        assertTrue(
            "ItemType.Game shimmer must use horizontal ListMediaShimmerCard in List mode",
            shimmerBranch.contains("ItemType.Game ->") && shimmerBranch.contains("ListMediaShimmerCard(")
        )
    }

    @Test
    fun allThreeSignOutButtonsTriggerRequestSignOutAndShellHostsConfirmationDialog() {
        val shellText = File(javaRoot(), "app/kurozora/ui/components/KurozoraShell.kt").readText()
        assertTrue(
            "KurozoraAdaptiveShell must host confirmation AlertDialog when isSignOutConfirmOpen",
            shellText.contains("if (appState.isSignOutConfirmOpen)") &&
                shellText.contains("R.string.sign_out_confirm_title") &&
                shellText.contains("R.string.sign_out_confirm_message")
        )

        val drawerSection = shellText
            .substringAfter("MobileDrawerTextRow(stringResource(R.string.nav_sign_out)")
            .substringBefore("} else {")
        assertTrue(
            "MobileHamburgerDrawer Sign Out must call requestSignOut()",
            drawerSection.contains("appState.requestSignOut()")
        )
        assertFalse(
            "MobileHamburgerDrawer Sign Out must not call immediate signOut()",
            drawerSection.contains("appState.signOut()")
        )

        val dropdownSection = shellText
            .substringAfter("fun UserMoreSettingsDropdown(")
            .substringBefore("DropdownMenuItem(\n                text = { Text(stringResource(R.string.nav_sign_in)")
        assertTrue(
            "UserMoreSettingsDropdown Sign Out must call requestSignOut()",
            dropdownSection.contains("appState.requestSignOut()")
        )
        assertFalse(
            "UserMoreSettingsDropdown Sign Out must not call immediate signOut()",
            dropdownSection.contains("appState.signOut()")
        )

        val settingsSubText = File(javaRoot(), "app/kurozora/ui/screens/profile/settings/SettingsSubScreens.kt").readText()
        val accountSignOutSection = settingsSubText
            .substringAfter("key = SettingsPrefKeys.ACCOUNT_SIGN_OUT,")
            .substringBefore("key = SettingsPrefKeys.ACCOUNT_DELETE_ACCOUNT,")
        assertTrue(
            "Settings ACCOUNT_SIGN_OUT must call requestSignOut()",
            accountSignOutSection.contains("appState.requestSignOut()")
        )
        assertFalse(
            "Settings ACCOUNT_SIGN_OUT must not call immediate signOut()",
            accountSignOutSection.contains("appState.signOut()")
        )
    }
}
