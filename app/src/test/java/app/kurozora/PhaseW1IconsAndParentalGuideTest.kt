package app.kurozora

import app.kurozora.core.media.MusicStreamingService
import app.kurozora.ui.R
import app.kurozora.ui.components.brandIconRes
import app.kurozora.ui.screens.detail.parentalguide.ParentsGuideSortOrder
import app.kurozora.ui.screens.detail.parentalguide.formatRelativeEntryAge
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideCategoryIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideDepictionIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideFrequencyIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideSeverityColor
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideSeverityIcon
import app.kurozora.ui.screens.detail.parentalguide.sortParentalGuideEntries
import app.kurozora.ui.screens.settings.components.Preference
import app.kurozora.ui.theme.KurozoraThemes
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideDepiction
import kurozorakit.data.enums.ParentalGuideFrequency
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.models.parentalguide.ParentalGuideEntry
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

    @Test
    fun songDetailUsesCompactActionsAndGroupedMoreMenu() {
        val mainDir = findMainDir()
        val songDetailFile = File(mainDir, "java/app/kurozora/ui/screens/detail/song/SongDetailScreen.kt")
        val songDetailSource = songDetailFile.readText()
        val actionStart = songDetailSource.indexOf("// Primary Playback, Share, Edit & More Actions Row")
        val actionEnd = songDetailSource.indexOf("if (playbackError != null)", actionStart)
        assertTrue("Song detail actions row must exist", actionStart >= 0 && actionEnd > actionStart)
        val actionRow = songDetailSource.substring(actionStart, actionEnd)

        assertFalse("Song detail must not render an inline synced lyrics card", songDetailSource.contains("InlineSyncedLyricsCard(\n            song = song"))
        assertFalse("Song detail must not render the separate synced lyrics action", actionRow.contains("R.string.song_synced_lyrics_btn"))
        assertFalse("Song detail must not render a separate listen-on action", actionRow.contains(".clickable { launchStreamingService(preferredServiceEnum) }"))
        assertTrue("Preview action must remain", actionRow.contains("R.string.song_preview"))
        assertTrue("Share icon action must remain", actionRow.contains("Icons.Default.Share"))
        assertTrue("Edit icon action must remain", actionRow.contains("Icons.Default.Edit"))
        assertTrue("More icon action must remain", actionRow.contains("Icons.Default.MoreHoriz"))

        assertTrue("More menu must include a View on submenu", songDetailSource.contains("R.string.player_view_on") && songDetailSource.contains("\"view_on\""))
        assertTrue("More menu must include a Copy submenu", songDetailSource.contains("R.string.action_copy") && songDetailSource.contains("\"copy\""))
        assertTrue("More menu must retain service destinations", songDetailSource.contains("MusicStreamingService.ConcreteServices.forEach"))
        assertTrue("More menu must retain title and link copying", songDetailSource.contains("R.string.player_copy_title") && songDetailSource.contains("R.string.player_copy_link"))
        assertTrue("More menu must retain sharing", songDetailSource.contains("R.string.action_share"))
        assertTrue("Contribution edit action must remain permission-gated", songDetailSource.contains("if (appState.canContribute)"))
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

        // Every frequency and depiction level has a distinct Material icon
        val freqIcons = ParentalGuideFrequency.entries.map { parentalGuideFrequencyIcon(it) }
        assertEquals(
            "All 3 ParentalGuideFrequency values must map to distinct icons",
            ParentalGuideFrequency.entries.size,
            freqIcons.toSet().size,
        )
        val depIcons = ParentalGuideDepiction.entries.map { parentalGuideDepictionIcon(it) }
        assertEquals(
            "All 3 ParentalGuideDepiction values must map to distinct icons",
            ParentalGuideDepiction.entries.size,
            depIcons.toSet().size,
        )

        // Theme-aware severity colors: light vs dark mild contrast and unrated neutral state
        val lightMild = parentalGuideSeverityColor(ParentalGuideRating.mild, KurozoraThemes.DayLight)
        val darkMild = parentalGuideSeverityColor(ParentalGuideRating.mild, KurozoraThemes.NightDark)
        assertNotEquals("Mild severity color should adapt between light and dark themes", lightMild, darkMild)
        assertEquals(
            KurozoraThemes.NightDark.textSecondary,
            parentalGuideSeverityColor(ParentalGuideRating.none, KurozoraThemes.NightDark, hasVotes = false),
        )

        // Static structural checks across the modularized parentalguide package
        val pgDir = File(findMainDir(), "java/app/kurozora/ui/screens/detail/parentalguide")
        val pgSources = pgDir.listFiles { f -> f.extension == "kt" }
            ?.joinToString("\n") { it.readText() }
            .orEmpty()
        assertTrue("Must render ParentalGuideDistributionBar", pgSources.contains("ParentalGuideDistributionBar("))
        assertTrue("Must use category icon helper", pgSources.contains("parentalGuideCategoryIcon("))
        assertTrue("Must use severity icon helper", pgSources.contains("parentalGuideSeverityIcon("))
        assertTrue("Must use frequency icon helper", pgSources.contains("parentalGuideFrequencyIcon("))
        assertTrue("Must use depiction icon helper", pgSources.contains("parentalGuideDepictionIcon("))
        assertTrue("Must render ThumbsUp icon in entry footer", pgSources.contains("Icons.Filled.ThumbUp") && pgSources.contains("Icons.Outlined.ThumbUp"))
        assertTrue("Must render ThumbsDown icon in entry footer", pgSources.contains("Icons.Filled.ThumbDown") && pgSources.contains("Icons.Outlined.ThumbDown"))
        assertTrue("Must render MoreHoriz overflow menu", pgSources.contains("Icons.Rounded.MoreHoriz") && pgSources.contains("DropdownMenu("))
        assertTrue("Must preserve InlineTranslateActionRow(translateLabelRes = R.string.translate_entry)", pgSources.contains("translateLabelRes = R.string.translate_entry"))
        assertTrue("Must fix footer external links with ExternalLinkUtils.openExternalUrl", pgSources.contains("ExternalLinkUtils.openExternalUrl(context, u)"))
        assertFalse("Must not retain legacy placeholder alert for external links", pgSources.contains("External destination:"))
    }

    @Test
    fun parentsGuideSortingAndRelativeAge_behaveDeterministically() {
        val e1 = ParentalGuideEntry(
            id = "1",
            attributes = ParentalGuideEntry.Attributes(
                rating = ParentalGuideRating.mild,
                helpfulCount = 10,
                unhelpfulCount = 1,
                createdAtTimestamp = 1000L,
            )
        )
        val e2 = ParentalGuideEntry(
            id = "2",
            attributes = ParentalGuideEntry.Attributes(
                rating = ParentalGuideRating.severe,
                helpfulCount = 3,
                unhelpfulCount = 0,
                createdAtTimestamp = 5000L,
            )
        )
        val e3 = ParentalGuideEntry(
            id = "3",
            attributes = ParentalGuideEntry.Attributes(
                rating = ParentalGuideRating.moderate,
                helpfulCount = 2,
                unhelpfulCount = 4,
                createdAtTimestamp = 3000L,
            )
        )
        val all = listOf(e3, e2, e1)

        assertEquals(listOf("1", "2", "3"), sortParentalGuideEntries(all, ParentsGuideSortOrder.MOST_HELPFUL).map { it.id })
        assertEquals(listOf("2", "3", "1"), sortParentalGuideEntries(all, ParentsGuideSortOrder.NEWEST).map { it.id })
        assertEquals(listOf("2", "3", "1"), sortParentalGuideEntries(all, ParentsGuideSortOrder.HIGHEST_SEVERITY).map { it.id })

        val now = 10_000_000L
        assertEquals(null, formatRelativeEntryAge(null, now))
        assertEquals("now", formatRelativeEntryAge(now - 20L, now))
        assertEquals("5m", formatRelativeEntryAge(now - 300L, now))
        assertEquals("2h", formatRelativeEntryAge(now - 7_200L, now))
        assertEquals("3d", formatRelativeEntryAge(now - 3 * 86_400L, now))
    }

    // -------------------------------------------------------------------------
    // 4. All pg_* Strings Across All 7 Locales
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
            "pg_unrated",
            "pg_sort_helpful",
            "pg_sort_newest",
            "pg_sort_severity",
            "pg_show_spoilers",
            "pg_hide_spoilers",
            "pg_edit_entry_title",
            "pg_delete_confirm_title",
            "pg_delete_confirm_message",
            "pg_entry_deleted",
            "pg_entry_updated",
            "pg_show_more",
            "pg_show_less",
            "pg_votes_count_fmt",
            "pg_entries_count_fmt",
            "pg_breakdown_title",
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
            assertTrue("$dir pg_votes_count_fmt must contain %1\$d", map["pg_votes_count_fmt"]!!.contains("%1\$d"))
            assertTrue("$dir pg_entries_count_fmt must contain %1\$d", map["pg_entries_count_fmt"]!!.contains("%1\$d"))
            val consensus = map["pg_consensus_fmt"]!!
            assertTrue(
                "$dir pg_consensus_fmt must contain %1\$d, %2\$d, %3\$s",
                consensus.contains("%1\$d") && consensus.contains("%2\$d") && consensus.contains("%3\$s"),
            )
        }
    }
}
