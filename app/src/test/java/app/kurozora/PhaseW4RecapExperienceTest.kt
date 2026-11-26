package app.kurozora

import androidx.compose.ui.graphics.Color
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.recap.RecapItemState
import app.kurozora.ui.screens.recap.RecapItemViewModel
import app.kurozora.ui.screens.recap.generateRecapSpectrumColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.recap.RecapResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase W-4 Verification Suite:
 * 1. Official spectrum color determinism (`generateRecapSpectrumColor`) across years.
 * 2. `RecapItemViewModel` deep-link pre-selection (`loadRecaps(initialYear, initialMonth)`),
 *    `selectYear(year)` period switching, and `openRecapFromArchive(recap)`.
 * 3. Preservation of `Phase7SocialFeedNotificationsTest` honest empty-state invariants.
 * 4. 7-locale `recap_*` XML key & placeholder parity across all 7 `strings.xml` files.
 * 5. Static source verification of faithful official Re:CAP components & route deep-links.
 */
class PhaseW4RecapExperienceTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun findMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private suspend fun awaitUntil(timeoutMs: Long = 2_000L, predicate: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                delay(5L)
            }
        }
    }

    @Test
    fun generateRecapSpectrumColor_isDeterministicAcrossOfficialYears() {
        val c2026 = generateRecapSpectrumColor(2026)
        val c2025 = generateRecapSpectrumColor(2025)
        val c2024 = generateRecapSpectrumColor(2024)
        val c2023 = generateRecapSpectrumColor(2023)

        assertEquals(Color.hsv(150f, 0.68f, 0.82f), c2026) // emerald teal
        assertEquals(Color.hsv(188f, 0.68f, 0.82f), c2025) // cyan
        assertEquals(Color.hsv(226f, 0.68f, 0.82f), c2024) // cobalt
        assertEquals(Color.hsv(264f, 0.68f, 0.82f), c2023) // purple

        // Repeatability & non-negative hue wrap for future years
        assertEquals(c2026, generateRecapSpectrumColor(2026))
        val c2031 = generateRecapSpectrumColor(2031)
        assertEquals(Color.hsv(320f, 0.68f, 0.82f), c2031)
    }

    @Test
    fun recapItemViewModel_preSelectsInitialYearMonthAndSwitchesYearsCleanly() = runBlocking {
        val currentYear = LocalDate.now().year
        val pastYear = currentYear - 1
        val olderYear = currentYear - 2

        val rCurrentMay = Recap(
            id = "recap-$currentYear-5",
            attributes = Recap.Attributes(year = currentYear, month = 5, description = "May recap"),
        )
        val rCurrentJan = Recap(
            id = "recap-$currentYear-1",
            attributes = Recap.Attributes(year = currentYear, month = 1, description = "Jan recap"),
        )
        val rPastYear = Recap(
            id = "recap-$pastYear-0",
            attributes = Recap.Attributes(year = pastYear, month = 0, description = "$pastYear Year in Review"),
        )
        val rPastNov = Recap(
            id = "recap-$pastYear-11",
            attributes = Recap.Attributes(year = pastYear, month = 11, description = "Nov recap"),
        )
        val rOlderYear = Recap(
            id = "recap-$olderYear-0",
            attributes = Recap.Attributes(year = olderYear, month = 0, description = "$olderYear Year in Review"),
        )

        val recapsPayload = listOf(rCurrentMay, rCurrentJan, rPastYear, rPastNov, rOlderYear)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me/recap") { _, _ ->
                MockRouteResponse(200, json.encodeToString(RecapResponse(recapsPayload, next = null)))
            }
        }

        // 1. Deep-link pre-selection (?year=pastYear&month=11)
        val vm = RecapItemViewModel(kit, null, ItemBatchFetcher(kit))
        vm.loadRecaps(isArchiveMode = false, initialYear = pastYear, initialMonth = 11)
        awaitUntil { !vm.state.value.isLoading && !vm.state.value.isLoadingDetails && vm.state.value.selectedRecap != null }

        assertEquals(rPastNov.id, vm.state.value.selectedRecap?.id)
        assertEquals(pastYear, vm.state.value.selectedYear)
        assertEquals(11, vm.state.value.selectedMonth)
        assertEquals(listOf(currentYear, pastYear, olderYear), vm.state.value.availableYears)
        assertFalse(vm.state.value.showingArchiveGrid)

        // 2. selectYear(olderYear) -> prefers yearly month == 0 for past years
        vm.selectYear(olderYear)
        awaitUntil { vm.state.value.selectedRecap?.id == rOlderYear.id && !vm.state.value.isLoadingDetails }
        assertEquals(olderYear, vm.state.value.selectedYear)
        assertEquals(0, vm.state.value.selectedMonth)

        // 3. selectYear(currentYear) -> prefers latest available month for current year
        vm.selectYear(currentYear)
        awaitUntil { vm.state.value.selectedRecap?.id == rCurrentMay.id && !vm.state.value.isLoadingDetails }
        assertEquals(currentYear, vm.state.value.selectedYear)
        assertEquals(5, vm.state.value.selectedMonth)

        // 4. Archive mode opens grid first, openRecapFromArchive exits grid into selected detail
        val archiveVm = RecapItemViewModel(kit, null, ItemBatchFetcher(kit))
        archiveVm.loadRecaps(isArchiveMode = true)
        awaitUntil { !archiveVm.state.value.isLoading && archiveVm.state.value.recaps.size == 5 }
        assertTrue(archiveVm.state.value.showingArchiveGrid)

        archiveVm.openRecapFromArchive(rPastYear)
        awaitUntil { archiveVm.state.value.selectedRecap?.id == rPastYear.id && !archiveVm.state.value.isLoadingDetails }
        assertFalse(archiveVm.state.value.showingArchiveGrid)
        assertEquals(pastYear, archiveVm.state.value.selectedYear)
        assertEquals(0, archiveVm.state.value.selectedMonth)
    }

    @Test
    fun phase7RecapInvariants_arePreservedWithZeroFakeFallback() = runBlocking {
        val defaultState = RecapItemState()
        assertEquals(LocalDate.now().year.toString(), defaultState.currentYear)
        assertTrue(defaultState.recaps.isEmpty())

        val emptyKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me/recap") { _, _ ->
                MockRouteResponse(200, json.encodeToString(RecapResponse(emptyList(), next = null)))
            }
        }
        val emptyVm = RecapItemViewModel(emptyKit)
        emptyVm.fetchRecaps()
        awaitUntil { !emptyVm.state.value.isLoading }

        assertTrue(emptyVm.state.value.recaps.isEmpty())
        assertNull(emptyVm.state.value.selectedRecap)
        assertNull(emptyVm.state.value.selectedYear)
        assertTrue(emptyVm.state.value.recapItems.isEmpty())
        assertFalse(emptyVm.state.value.showingArchiveGrid)

        val populatedKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }
        val populatedVm = RecapItemViewModel(populatedKit, null, ItemBatchFetcher(populatedKit))
        populatedVm.fetchRecaps()
        awaitUntil { populatedVm.state.value.recaps.isNotEmpty() && !populatedVm.state.value.isLoading && !populatedVm.state.value.isLoadingDetails }
        assertNotNull(populatedVm.state.value.selectedRecap)
        assertTrue(populatedVm.state.value.recapItems.isNotEmpty() || populatedVm.state.value.recapStats.isNotEmpty())
    }

    @Test
    fun recapStrings_haveFullKeyAndPlaceholderParityAcrossAllSevenLocales() {
        val resDir = File(findMainRoot(), "res")
        val locales = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val requiredKeys = listOf(
            "recap_loading_tagline",
            "recap_intro_arc_fmt",
            "recap_total_series_fmt",
            "recap_your_habits",
            "recap_your_activity",
            "recap_milestones_heading",
            "recap_milestone_label",
            "recap_minutes_watched",
            "recap_episodes_watched",
            "recap_minutes_read",
            "recap_chapters_read",
            "recap_minutes_played",
            "recap_games_played",
            "recap_top_percentile_fmt",
            "recap_archive_subtitle",
            "recap_guest_desc",
            "recap_share_summary_title",
            "recap_year_pill",
            "recap_cat_shows_of_year_fmt",
            "recap_cat_literatures_of_year_fmt",
            "recap_cat_games_of_year_fmt",
            "recap_your_top_shows",
            "recap_your_top_literatures",
            "recap_your_top_games",
            "recap_episodes_count_fmt",
            "recap_chapters_count_fmt",
            "recap_minutes_count_fmt",
            "recap_share_action",
            "recap_percentile_watchers",
            "recap_percentile_readers",
            "recap_percentile_players",
            "recap_avg_rating_caption_fmt",
            "recap_guest_highlights_bullet",
        )

        val placeholderRegex = Regex("%\\d+\\$[sd]")
        val baseStrings = parseStringsXml(File(resDir, "values/strings.xml"))
        val baseRecapKeys = baseStrings.keys.filter { it.startsWith("recap_") }.toSet()

        requiredKeys.forEach { key ->
            assertTrue("Missing required key '$key' in values/strings.xml", key in baseStrings)
        }

        locales.forEach { folder ->
            val localeStrings = parseStringsXml(File(resDir, "$folder/strings.xml"))
            val localeRecapKeys = localeStrings.keys.filter { it.startsWith("recap_") }.toSet()
            assertEquals("recap_* key mismatch in $folder/strings.xml", baseRecapKeys, localeRecapKeys)

            baseRecapKeys.forEach { key ->
                val expectedPlaceholders = placeholderRegex.findAll(baseStrings.getValue(key)).map { it.value }.toSet()
                val actualPlaceholders = placeholderRegex.findAll(localeStrings.getValue(key)).map { it.value }.toSet()
                assertEquals(
                    "Placeholder mismatch for '$key' in $folder/strings.xml",
                    expectedPlaceholders,
                    actualPlaceholders,
                )
            }
        }
    }

    @Test
    fun recapScreenAndNavigation_containAllOfficialVisualComponentsAndDeepLinks() {
        val mainRoot = findMainRoot()
        val recapSource = File(mainRoot, "java/app/kurozora/ui/screens/recap/RecapItemScreen.kt").readText()
        val exploreSource = File(mainRoot, "java/app/kurozora/ui/screens/explore/ExploreScreen.kt").readText()
        val itemListSource = File(mainRoot, "java/app/kurozora/ui/screens/list/ItemListScreen.kt").readText()
        val routerSource = File(mainRoot, "java/app/kurozora/ui/navigation/KurozoraRouter.kt").readText()

        listOf(
            "fun generateRecapSpectrumColor(",
            "RecapSpectrumBackdrop(",
            "DropdownMenu(",
            "availableYears",
            "RecapPeriodPickerStrip(",
            "ExternalLinkUtils.shareText(",
            "RecapPulsingLoadingHero(",
            "R.drawable.kurozora_recap_banner",
            "RecapArchiveGridSection(",
            "BoxWithConstraints",
            "RecapMediaShelfSection(",
            "KurozoraPosterArtwork(",
            "RecapGenreLockupSection(",
            "RecapEntityShelfSection(",
            "HABIT_STAT_TYPES",
            "ACTIVITY_STAT_TYPES",
            "RecapStatLockup(",
            "MilestoneLockup(",
            "MilestoneCircularRing(",
            "drawArc(",
            "RecapTopPercentileCard(",
            "ExternalLinkUtils.openExternalUrl(",
        ).forEach { token ->
            assertTrue("Expected '$token' in RecapItemScreen.kt", recapSource.contains(token))
        }

        assertFalse(
            "Footer stub alert must be removed from RecapItemScreen.kt",
            recapSource.contains("External destination:"),
        )

        assertTrue(
            "ExploreScreen RecapCard should deep-link with year and month",
            exploreSource.contains("/recap?year=\${item.attributes.year}&month=\${item.attributes.month}"),
        )
        assertTrue(
            "ItemListScreen RecapCard should deep-link with year and month",
            itemListSource.contains("/recap?year=\${item.attributes.year}&month=\${item.attributes.month}"),
        )
        assertTrue(
            "KurozoraRouter should forward initialYear and initialMonth to RecapItemScreen",
            routerSource.contains("initialYear =") && routerSource.contains("initialMonth ="),
        )
    }

    private fun parseStringsXml(file: File): Map<String, String> {
        assertTrue("Expected strings.xml at ${file.path}", file.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val name = el.getAttribute("name")
            if (name.isNotBlank()) {
                map[name] = el.textContent
            }
        }
        return map
    }
}
