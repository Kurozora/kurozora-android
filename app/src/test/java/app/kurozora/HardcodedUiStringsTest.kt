package app.kurozora

import app.kurozora.test.ResourceStrings
import app.kurozora.ui.R
import app.kurozora.ui.screens.detail.detailInfoLabelRes
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.filterSettingsSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Catches English text written straight into UI code instead of `strings.xml`.
 *
 * It looks at `Text("…")` and named arguments such as `title = "…"`, `contentDescription = "…"`
 * or `fooLabel = "…"` whose literal starts with a capital letter. Literals passed by position
 * (for example `presentAlert("Title", "Message")`) are not seen, so this is a safety net, not a proof.
 */
class HardcodedUiStringsTest {

    private val sourceRoot = File("src/main/java/app/kurozora")

    private val pattern = Regex(
        """(?:\bText\(\s*|\b(?:title|message|subtitle|label|text|contentDescription|description|placeholder|header|summary|hint|\w+Label|\w+Title|\w+Text|\w+Message)\s*=\s*)"([A-Z][^"\\]*(?:\\.[^"\\]*)*)""""
    )

    /** Files that hold an English twin on purpose (tests, pack metadata, endonyms, fallbacks next to a resource id). */
    private val exemptFiles = setOf(
        "ui/components/UserBadges.kt",
        "ui/components/TopBanner.kt",
        "core/stickers/KuroChanStickerCatalog.kt",
        "core/i18n/AppLocaleManager.kt",
    )

    /** Brand names, wordmarks and showcase sample content that stay the same in every language. */
    private val brandAndShowcase = setOf(
        "ui/components/KurozoraShell.kt" to "Kurozora",
        "ui/components/cards/RecapCard.kt" to "Re:CAP",
        "ui/screens/explore/ExploreScreen.kt" to "Kurozora Re:CAP",
        "ui/screens/profile/settings/ThemeStoreContent.kt" to "Kurozora Chronicles",
        "ui/screens/recap/RecapItemScreen.kt" to "KUROZORA Re:CAP",
        "ui/screens/recap/RecapItemScreen.kt" to "Re:CAP",
        "ui/screens/subscription/KurozoraPlusScreen.kt" to "KUROZORA+",
        "ui/screens/subscription/KurozoraPlusScreen.kt" to "Kurozora",
        "ui/screens/subscription/KurozoraPlusScreen.kt" to "Night OLED",
        "ui/screens/subscription/KurozoraPlusScreen.kt" to "One Piece · Episode 1001",
        "ui/screens/subscription/KurozoraPlusScreen.kt" to "Royal Blue",
        "ui/screens/subscription/KurozoraPlusScreen.kt" to "Sakura Light",
        "ui/screens/subscription/PurchaseShowcaseComponents.kt" to "Kirito",
        "ui/screens/subscription/TipJarScreen.kt" to "Kurozora",
        "ui/screens/welcome/WelcomeScreen.kt" to "Kurozora",
        "ui/screens/welcome/WelcomeScreen.kt" to "Kurozora API v\$apiVer",
        "ui/screens/welcome/WelcomeScreen.kt" to "Kurozora: ✓",
        "widget/KurozoraScheduleWidget.kt" to "KUROZORA",
        // The custom theme editor is hidden on purpose (AGENTS.md 4.4 #2).
        "ui/state/KurozoraAppState.kt" to "Live custom theme created in /theme-store/create",
        "ui/state/KurozoraAppState.kt" to "Your custom color palette",
    )

    /**
     * Known English messages that still have to move to resources. This list may only shrink:
     * remove an entry once its text is localized.
     */
    private val knownDebt = setOf(
        "core/local/sync/LibrarySyncEngine.kt" to "Sync cancelled",
        "ui/screens/auth/AuthViewModel.kt" to "Please enter a valid 20-character recovery code.",
        "ui/screens/auth/AuthViewModel.kt" to "Please enter a valid 6-digit authenticator code.",
        "ui/screens/detail/character/CharacterDetailViewModel.kt" to "Character #\$characterId was not found.",
        "ui/screens/detail/episode/EpisodeDetailViewModel.kt" to "Episode #\$episodeId was not found.",
        "ui/screens/detail/person/PersonDetailViewModel.kt" to "Person #\$personId was not found.",
        "ui/screens/detail/season/SeasonDetailViewModel.kt" to "Season #\$seasonId was not found.",
        "ui/screens/detail/song/SongDetailViewModel.kt" to "Song #\$songId was not found.",
        "ui/screens/detail/studio/StudioDetailViewModel.kt" to "Studio #\$studioId was not found.",
        "ui/screens/feed/FeedViewModel.kt" to "Please sign in to post to the feed.",
        "ui/screens/profile/ProfileViewModel.kt" to "Sign in to view your Kurozora profile.",
        "ui/screens/profile/ProfileViewModel.kt" to "User profile was not found.",
    )

    /** Detail info-card keys are stable English ids that `localizedDetailInfoTitle` translates at render time. */
    private val detailInfoKeys = detailInfoLabelRes.keys

    private fun scan(): Set<Pair<String, String>> {
        val found = mutableSetOf<Pair<String, String>>()
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val path = file.relativeTo(sourceRoot).invariantSeparatorsPath
            if (path in exemptFiles) return@forEach
            file.readLines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) return@forEach
                pattern.findAll(line).forEach { match ->
                    val value = match.groupValues[1]
                    if (' ' !in value && value.length < 4) return@forEach
                    if (value in detailInfoKeys) return@forEach
                    found += path to value
                }
            }
        }
        return found
    }

    @Test
    fun noNewHardcodedUiStrings() {
        assertTrue("Run from the app module directory", sourceRoot.isDirectory)
        val unexpected = scan() - brandAndShowcase - knownDebt
        assertTrue(
            "Move these strings to res/values*/strings.xml (all 7 locales) or, for brand names, add them to the allowlist:\n" +
                unexpected.sortedBy { it.first }.joinToString("\n") { "  ${it.first}: \"${it.second}\"" },
            unexpected.isEmpty(),
        )
    }

    @Test
    fun knownDebtListOnlyShrinks() {
        val stale = knownDebt - scan()
        assertTrue(
            "These strings are localized now; remove them from knownDebt:\n" + stale.joinToString("\n"),
            stale.isEmpty(),
        )
    }

    @Test
    fun everyDetailInfoKeyHasATranslationInEveryLocale() {
        val locales = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        locales.forEach { dir ->
            val strings = ResourceStrings(dir)
            detailInfoLabelRes.forEach { (key, res) ->
                assertTrue("$dir is missing the label for \"$key\"", strings(res).isNotBlank())
            }
        }
        assertEquals("TV Rating", ResourceStrings.English(detailInfoLabelRes.getValue("TV Rating")))
    }

    @Test
    fun settingsSearchMatchesLocalizedText() {
        val turkish = ResourceStrings("values-tr")
        val index = buildSettingsSearchIndex()
        val title = turkish(R.string.settings_app_theme)
        assertNotEquals("The Turkish title must differ from English", ResourceStrings.English(R.string.settings_app_theme), title)

        val results = filterSettingsSearch(index, title, turkish)
        assertTrue("Searching the Turkish title should find the app theme row", results.any { it.titleRes == R.string.settings_app_theme })
        assertTrue(results.first().breadcrumb(turkish).startsWith(turkish(SettingsCategory.APPEARANCE.titleRes)))
    }
}
