package app.kurozora

import app.kurozora.core.media.MusicStreamingService
import app.kurozora.ui.R
import app.kurozora.ui.components.brandIconRes
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideCategoryIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideSeverityIcon
import app.kurozora.ui.screens.settings.components.Preference
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PhaseW1IconsAndParentalGuideTest {

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun findResDir(): File = File(findMainDir(), "res")

    private fun parseStringsXml(file: File): Map<String, String> {
        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val document = docBuilder.parse(file)
        document.documentElement.normalize()
        val nodes = document.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            map[el.getAttribute("name").trim()] = el.textContent.orEmpty().trim()
        }
        return map
    }

    // -------------------------------------------------------------------------
    // 1. All 6 Music Brand VectorDrawables & brandIconRes() Mapping
    // -------------------------------------------------------------------------

    @Test
    fun musicStreamingBrandDrawables_existAsMonochromeVectorsAndMapAllSixServices() {
        val drawableDir = File(findResDir(), "drawable")
        val musicDrawables = listOf(
            "ic_brand_apple_music.xml",
            "ic_brand_spotify.xml",
            "ic_brand_youtube_music.xml",
            "ic_brand_youtube.xml",
            "ic_brand_deezer.xml",
            "ic_brand_amazon_music.xml",
        )
        musicDrawables.forEach { fileName ->
            val file = File(drawableDir, fileName)
            assertTrue("Missing music brand vector drawable: ${file.path}", file.exists())
            val xml = file.readText()
            assertTrue("Expected <vector> root in $fileName", xml.contains("<vector"))
            assertTrue("Expected monochrome #FFFFFFFF fill in $fileName", xml.contains("#FFFFFFFF"))
        }

        // Verify all 6 concrete streaming services map to distinct authentic brand drawables
        val expectedMapping = mapOf(
            MusicStreamingService.APPLE_MUSIC to R.drawable.ic_brand_apple_music,
            MusicStreamingService.SPOTIFY to R.drawable.ic_brand_spotify,
            MusicStreamingService.YOUTUBE_MUSIC to R.drawable.ic_brand_youtube_music,
            MusicStreamingService.YOUTUBE to R.drawable.ic_brand_youtube,
            MusicStreamingService.DEEZER to R.drawable.ic_brand_deezer,
            MusicStreamingService.AMAZON_MUSIC to R.drawable.ic_brand_amazon_music,
        )
        expectedMapping.forEach { (service, expectedRes) ->
            assertEquals("Expected authentic brand drawable for $service", expectedRes, service.brandIconRes())
        }
        assertEquals(6, MusicStreamingService.ConcreteServices.map { it.brandIconRes() }.toSet().size)

        // Verify FullscreenLyricsOverlay removes redundant button and renders circular icon row
        val shellSource = File(findMainDir(), "java/app/kurozora/ui/components/KurozoraShell.kt").readText()
        val overlayStart = shellSource.indexOf("fun FullscreenLyricsOverlay(")
        val overlayEnd = shellSource.indexOf("fun GlobalAlertModal(", overlayStart)
        val overlayBody = shellSource.substring(overlayStart, overlayEnd)
        assertFalse("Redundant music_listen_full_on button must be removed", overlayBody.contains("music_listen_full_on"))
        assertTrue("Overlay must render brand vector icons via brandIconRes()", overlayBody.contains("brandIconRes()"))
        assertTrue("Overlay must render circular icon buttons", overlayBody.contains("CircleShape"))
    }

    // -------------------------------------------------------------------------
    // 2. Support Us Brand VectorDrawables & SettingsSubScreens Wiring
    // -------------------------------------------------------------------------

    @Test
    fun supportUsBrandDrawables_existAsMonochromeVectorsAndWireIntoSettings() {
        val drawableDir = File(findResDir(), "drawable")
        val donationDrawables = listOf(
            "ic_brand_patreon.xml",
            "ic_brand_kofi.xml",
            "ic_brand_opencollective.xml",
            "ic_brand_paypal.xml",
        )
        donationDrawables.forEach { fileName ->
            val file = File(drawableDir, fileName)
            assertTrue("Missing Support Us brand vector drawable: ${file.path}", file.exists())
            val xml = file.readText()
            assertTrue("Expected <vector> root in $fileName", xml.contains("<vector"))
            assertTrue("Expected monochrome #FFFFFFFF fill in $fileName", xml.contains("#FFFFFFFF"))
        }

        // Verify TextPreference supports iconRes
        val pref = Preference.PreferenceItem.TextPreference(
            key = "support_patreon",
            title = "Patreon",
            iconRes = R.drawable.ic_brand_patreon,
        )
        assertEquals(R.drawable.ic_brand_patreon, pref.iconRes)

        // Verify SettingsSubScreens.kt wires all 4 donation platforms to their brand iconRes
        val settingsSource = File(
            findMainDir(),
            "java/app/kurozora/ui/screens/profile/settings/SettingsSubScreens.kt",
        ).readText()
        val supportStart = settingsSource.indexOf("settings_group_support_us")
        assertTrue("Missing Support Us group in SettingsSubScreens.kt", supportStart >= 0)
        val supportEnd = settingsSource.indexOf("PreferenceScreenContent(", supportStart)
        assertTrue("Missing end of ExtrasSettingsSubScreen Support Us group", supportEnd > supportStart)
        val supportBlock = settingsSource.substring(supportStart, supportEnd)
        assertTrue("EXTRAS_PATREON must wire ic_brand_patreon", supportBlock.contains("EXTRAS_PATREON") && supportBlock.contains("iconRes = R.drawable.ic_brand_patreon"))
        assertTrue("EXTRAS_KOFI must wire ic_brand_kofi", supportBlock.contains("EXTRAS_KOFI") && supportBlock.contains("iconRes = R.drawable.ic_brand_kofi"))
        assertTrue("EXTRAS_OPEN_COLLECTIVE must wire ic_brand_opencollective", supportBlock.contains("EXTRAS_OPEN_COLLECTIVE") && supportBlock.contains("iconRes = R.drawable.ic_brand_opencollective"))
        assertTrue("EXTRAS_PAYPAL must wire ic_brand_paypal", supportBlock.contains("EXTRAS_PAYPAL") && supportBlock.contains("iconRes = R.drawable.ic_brand_paypal"))
    }

    // -------------------------------------------------------------------------
    // 3. ParentsGuideScreen UI Overhaul & ExternalLink Fix
    // -------------------------------------------------------------------------

    @Test
    fun parentsGuideScreen_hasDistinctIconsDistributionBarReviewStyleFooterAndRealExternalLinks() {
        // Every category has a distinct Material icon
        val catIcons = ParentalGuideCategory.entries.map { parentalGuideCategoryIcon(it) }
        assertEquals(
            "All 5 ParentalGuideCategory values must map to distinct icons",
            ParentalGuideCategory.entries.size,
            catIcons.toSet().size,
        )

        // Every severity level has a distinct Material icon
        val sevIcons = ParentalGuideRating.entries.map { parentalGuideSeverityIcon(it) }
        assertEquals(
            "All 4 ParentalGuideRating values must map to distinct icons",
            ParentalGuideRating.entries.size,
            sevIcons.toSet().size,
        )
        assertNotEquals(
            parentalGuideSeverityIcon(ParentalGuideRating.none),
            parentalGuideSeverityIcon(ParentalGuideRating.severe),
        )

        // Static structural checks on ParentsGuideScreen.kt
        val pgSource = File(
            findMainDir(),
            "java/app/kurozora/ui/screens/detail/parentalguide/ParentsGuideScreen.kt",
        ).readText()
        assertTrue("Must render ParentalGuideDistributionBar", pgSource.contains("ParentalGuideDistributionBar("))
        assertTrue("Must use category icon helper", pgSource.contains("parentalGuideCategoryIcon("))
        assertTrue("Must use severity icon helper", pgSource.contains("parentalGuideSeverityIcon("))
        assertTrue("Must render ThumbsUp icon in entry footer", pgSource.contains("Icons.Filled.ThumbUp") && pgSource.contains("Icons.Outlined.ThumbUp"))
        assertTrue("Must render ThumbsDown icon in entry footer", pgSource.contains("Icons.Filled.ThumbDown") && pgSource.contains("Icons.Outlined.ThumbDown"))
        assertTrue("Must render MoreHoriz overflow menu", pgSource.contains("Icons.Rounded.MoreHoriz") && pgSource.contains("DropdownMenu("))
        assertTrue("Must preserve InlineTranslateActionRow(translateLabelRes = R.string.translate_entry)", pgSource.contains("translateLabelRes = R.string.translate_entry"))
        assertTrue("Must fix footer external links with ExternalLinkUtils.openExternalUrl", pgSource.contains("ExternalLinkUtils.openExternalUrl(context, u)"))
        assertFalse("Must not retain legacy placeholder alert for external links", pgSource.contains("External destination:"))
    }

    // -------------------------------------------------------------------------
    // 4. All 11 New pg_* Strings Across All 7 Locales
    // -------------------------------------------------------------------------

    @Test
    fun parentalGuideStrings_existAcrossAllSevenLocalesWithPlaceholderParity() {
        val expectedKeys = listOf(
            "pg_summary",
            "pg_rated_fmt",
            "pg_no_votes_yet",
            "pg_no_entries_title",
            "pg_no_entries_desc",
            "pg_add_entry_cta",
            "pg_consensus_fmt",
            "pg_spoiler_tap_reveal",
            "pg_spoiler_badge",
            "pg_entry_copied",
            "pg_all_categories",
        )
        val localeDirs = listOf(
            "values",
            "values-tr",
            "values-ja",
            "values-es",
            "values-de",
            "values-fr",
            "values-ar",
        )
        val resDir = findResDir()
        localeDirs.forEach { dir ->
            val file = File(resDir, "$dir/strings.xml")
            assertTrue("Missing $dir/strings.xml", file.exists())
            val map = parseStringsXml(file)
            expectedKeys.forEach { key ->
                val value = map[key]
                assertTrue("Missing key '$key' in $dir/strings.xml", !value.isNullOrBlank())
            }
            assertTrue("$dir pg_rated_fmt must contain %1\$s", map["pg_rated_fmt"]!!.contains("%1\$s"))
            assertTrue("$dir pg_no_entries_desc must contain %1\$s", map["pg_no_entries_desc"]!!.contains("%1\$s"))
            val consensus = map["pg_consensus_fmt"]!!
            assertTrue(
                "$dir pg_consensus_fmt must contain %1\$d, %2\$d, %3\$s",
                consensus.contains("%1\$d") && consensus.contains("%2\$d") && consensus.contains("%3\$s"),
            )
        }
    }
}
