package app.kurozora

import app.kurozora.ui.screens.detail.LibraryRequiredAction
import app.kurozora.ui.screens.detail.detailHeroBannerHeightDp
import app.kurozora.ui.screens.detail.detailHeroCardTopPaddingDp
import app.kurozora.ui.screens.detail.requiresLibraryBeforeAction
import kurozorakit.data.enums.KKLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PhaseV1DetailHeroAndGuardsTest {

    // -------------------------------------------------------------------------
    // 1. Responsive 16:9 Hero Banner Height & Card Overlap Scaling
    // -------------------------------------------------------------------------

    @Test
    fun detailHeroBannerHeight_scalesResponsivelyAcrossFormFactors() {
        // Compact phones clamp cleanly to 260dp minimum
        assertEquals(260f, detailHeroBannerHeightDp(360f), 0.01f)
        assertEquals(260f, detailHeroBannerHeightDp(412f), 0.01f)

        // Medium / tablet scales proportionally at exact 16:9 ratio
        assertEquals(337.5f, detailHeroBannerHeightDp(600f), 0.01f)
        assertEquals(405f, detailHeroBannerHeightDp(720f), 0.01f)

        // Large tablet & wide desktop clamp cleanly to 460dp maximum
        assertEquals(460f, detailHeroBannerHeightDp(840f), 0.01f)
        assertEquals(460f, detailHeroBannerHeightDp(1280f), 0.01f)
    }

    @Test
    fun detailHeroCardTopPadding_tracksBannerHeightWithSafeFloor() {
        assertEquals(196f, detailHeroCardTopPaddingDp(detailHeroBannerHeightDp(360f)), 0.01f)
        assertEquals(196f, detailHeroCardTopPaddingDp(detailHeroBannerHeightDp(412f)), 0.01f)
        assertEquals(273.5f, detailHeroCardTopPaddingDp(detailHeroBannerHeightDp(600f)), 0.01f)
        assertEquals(396f, detailHeroCardTopPaddingDp(detailHeroBannerHeightDp(840f)), 0.01f)
        assertEquals(396f, detailHeroCardTopPaddingDp(detailHeroBannerHeightDp(1280f)), 0.01f)

        // Minimum floor safeguard for artificially small inputs
        assertEquals(180f, detailHeroCardTopPaddingDp(200f), 0.01f)
    }

    // -------------------------------------------------------------------------
    // 2. Favorite & Reminder Library-Membership Guard Logic
    // -------------------------------------------------------------------------

    @Test
    fun requiresLibraryBeforeAction_blocksOnlyWhenNotInLibraryAndEnabling() {
        assertEquals(setOf(LibraryRequiredAction.FAVORITE, LibraryRequiredAction.REMINDER), LibraryRequiredAction.entries.toSet())

        // Not in library + trying to enable -> blocked
        assertTrue(requiresLibraryBeforeAction(KKLibrary.Status.NONE, isCurrentlyActive = false))

        // Not in library + trying to disable an already-active toggle -> allowed
        assertFalse(requiresLibraryBeforeAction(KKLibrary.Status.NONE, isCurrentlyActive = true))

        // Already in library -> always allowed regardless of current toggle state
        val trackedStatuses = listOf(
            KKLibrary.Status.INPROGRESS,
            KKLibrary.Status.PLANNING,
            KKLibrary.Status.COMPLETED,
            KKLibrary.Status.ONHOLD,
            KKLibrary.Status.DROPPED,
            KKLibrary.Status.INTERESTED,
            KKLibrary.Status.IGNORED,
        )
        trackedStatuses.forEach { status ->
            assertFalse("Expected $status to allow enabling", requiresLibraryBeforeAction(status, isCurrentlyActive = false))
            assertFalse("Expected $status to allow disabling", requiresLibraryBeforeAction(status, isCurrentlyActive = true))
        }
    }

    // -------------------------------------------------------------------------
    // 3. 7-Locale Localization Verification for library_required_* Keys
    // -------------------------------------------------------------------------

    @Test
    fun libraryRequiredStrings_existAndAreLocalizedAcrossAllSevenLocales() {
        val resRoot = listOf(File("src/main/res"), File("app/src/main/res")).firstOrNull { it.exists() }
        assertTrue("Expected Android res directory to exist", resRoot != null && resRoot.exists())

        val localeDirs = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val requiredKeys = listOf(
            "library_required_title",
            "library_required_favorite_msg",
            "library_required_reminder_msg",
            "library_required_add_action",
        )

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val parsedByLocale = linkedMapOf<String, Map<String, String>>()

        localeDirs.forEach { dir ->
            val xmlFile = File(resRoot!!, "$dir/strings.xml")
            assertTrue("Missing ${xmlFile.path}", xmlFile.exists())
            val document = docBuilder.parse(xmlFile)
            document.documentElement.normalize()
            val nodes = document.getElementsByTagName("string")
            val map = linkedMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
                map[el.getAttribute("name")] = el.textContent.trim()
            }
            parsedByLocale[dir] = map
        }

        val english = parsedByLocale.getValue("values")
        requiredKeys.forEach { key ->
            assertTrue("English strings.xml missing $key", english[key]?.isNotBlank() == true)
        }

        localeDirs.filter { it != "values" }.forEach { dir ->
            val localeMap = parsedByLocale.getValue(dir)
            assertEquals("Key parity mismatch in $dir", english.keys, localeMap.keys)
            requiredKeys.forEach { key ->
                val value = localeMap[key].orEmpty()
                assertTrue("$dir missing non-blank value for $key", value.isNotBlank())
                assertNotEquals("$dir should localize $key instead of leaving English text", english[key], value)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. Static Source Verification for Stacked Layout & Pill Height Parity
    // -------------------------------------------------------------------------

    @Test
    fun detailAndEpisodeAndSeasonScreens_preservePhaseV1LayoutInvariants() {
        val javaRoot = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.exists() }
        assertTrue("Expected src/main/java directory to exist", javaRoot != null && javaRoot.exists())

        val detailContentSrc = File(javaRoot!!, "app/kurozora/ui/screens/detail/DetailContent.kt").readText()
        assertTrue(detailContentSrc.contains("BoxWithConstraints(modifier = Modifier.fillMaxWidth())"))
        assertTrue(detailContentSrc.contains("detailHeroBannerHeightDp(maxWidth.value)"))
        assertTrue(detailContentSrc.contains("detailHeroCardTopPaddingDp(bannerHeight.value)"))
        assertFalse("DetailContent should replace FlowRow with stacked 2-row Column", detailContentSrc.contains("FlowRow("))

        val pillIdx = detailContentSrc.indexOf("LibraryStatusPillButton(")
        val favIdx = detailContentSrc.indexOf("Icons.Default.Favorite")
        val remindIdx = detailContentSrc.indexOf("Icons.Default.Notifications")
        val editIdx = detailContentSrc.indexOf("Icons.Default.Edit")
        assertTrue("Expected LibraryStatusPillButton before Favorite/Remind/Edit", pillIdx in 0 until favIdx)
        assertTrue("Expected Favorite before Remind", favIdx < remindIdx)
        assertTrue("Expected Remind before Edit", remindIdx < editIdx)
        assertTrue(detailContentSrc.contains("requiresLibraryBeforeAction(libraryStatus, isFavorited)"))
        assertTrue(detailContentSrc.contains("requiresLibraryBeforeAction(libraryStatus, isReminded)"))
        assertTrue(detailContentSrc.contains("AlertDialog("))

        val shimmerSrc = File(javaRoot, "app/kurozora/ui/components/ShimmerEffect.kt").readText()
        assertTrue(shimmerSrc.contains("BoxWithConstraints(modifier = modifier.fillMaxWidth())"))
        assertTrue(shimmerSrc.contains("detailHeroBannerHeightDp(maxWidth.value)"))

        val episodeSrc = File(javaRoot, "app/kurozora/ui/screens/detail/episode/EpisodeDetailScreen.kt").readText()
        assertTrue(episodeSrc.contains(".height(30.dp)"))
        assertTrue(episodeSrc.contains(".widthIn(min = 94.dp)"))
        assertTrue(episodeSrc.contains(".clip(RoundedCornerShape(50.dp))"))
        assertTrue(episodeSrc.contains("softWrap = false"))
        assertTrue(episodeSrc.contains("requiresLibraryBeforeAction(knownShowLibraryStatus, isReminded)"))
        assertTrue(episodeSrc.contains("AlertDialog("))

        val seasonSrc = File(javaRoot, "app/kurozora/ui/screens/detail/season/SeasonDetailScreen.kt").readText()
        assertTrue(seasonSrc.contains(".height(30.dp)"))
        assertTrue(seasonSrc.contains("softWrap = false"))
    }

    @Test
    fun seasonDetail_keepsHeaderEditIconAndDefaultSeasonSummaryFields() {
        val javaRoot = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.exists() }
        assertTrue("Expected src/main/java directory to exist", javaRoot != null && javaRoot.exists())

        val seasonSrc = File(javaRoot!!, "app/kurozora/ui/screens/detail/season/SeasonDetailScreen.kt").readText()
        assertTrue(seasonSrc.contains("Icons.Default.Edit"))
        assertTrue(seasonSrc.contains("appState.navigate(\"/seasons/\${season.id}/edit\")"))
        assertFalse(seasonSrc.contains("SuggestEditActionButton"))
        assertFalse(seasonSrc.contains("showSeasonTitle = false"))
        assertFalse(seasonSrc.contains("showEpisodeCount = false"))
        assertFalse(seasonSrc.contains("selectedLetter"))
        assertFalse(seasonSrc.contains("listOf(\"All\", \"#\")"))

        val seasonCardSrc = File(javaRoot, "app/kurozora/ui/components/cards/SeasonCard.kt").readText()
        assertFalse(seasonCardSrc.contains("showSeasonTitle"))
        assertFalse(seasonCardSrc.contains("showEpisodeCount"))
        assertTrue(seasonCardSrc.contains("R.string.detail_info_episodes"))
        assertTrue(seasonCardSrc.contains("attrs.episodeCount"))
    }

    @Test
    fun seasonEpisodeToolbarKeepsPrimaryControlsAndMovesSecondaryActionsToOverflow() {
        val javaRoot = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.exists() }
        assertTrue("Expected src/main/java directory to exist", javaRoot != null && javaRoot.exists())

        val seasonSrc = File(javaRoot!!, "app/kurozora/ui/screens/detail/season/SeasonDetailScreen.kt").readText()
        assertFalse(seasonSrc.contains("CatalogSearchToolbarRow("))
        assertTrue(seasonSrc.contains("SeasonEpisodeSearchToolbar("))
        assertTrue(seasonSrc.contains("onSearchTipsClick = { appState.isSearchTipsModalOpen = true }"))
        assertTrue(seasonSrc.contains("R.string.random_episode"))
        assertTrue(seasonSrc.contains("viewModel.selectCanonFilter(it)"))
        assertTrue(seasonSrc.contains("viewModel.selectSortOption(option)"))
    }
}
