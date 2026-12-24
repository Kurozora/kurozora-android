package app.kurozora

import app.kurozora.ui.screens.subscription.tipJarGridColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase W-4 Verification Suite:
 * 1. Responsive Tip Jar 7-card Kurozora Pro showcase grid breakpoints (`tipJarGridColumns`).
 * 2. All 7 official One-Punch Man disaster-level tip tiers (`Wolf` through `Eternal`),
 *    7 official Kurozora Pro showcase cards, Pro active state, Restore Purchase, Legal Disclaimer,
 *    and `/legal/terms-of-use` + `/legal/privacy-policy` routes.
 * 3. Existence on disk of every `R.drawable.*` referenced in `TipJarScreen.kt`.
 * 4. 7-locale XML key and placeholder parity across `values`, `values-tr`, `values-ja`,
 *    `values-es`, `values-de`, `values-fr`, and `values-ar`.
 */
class PhaseW4TipJarTest {

    private fun findMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun readTipJarScreenSource(): String {
        val file = File(findMainRoot(), "java/app/kurozora/ui/screens/subscription/TipJarScreen.kt")
        assertTrue("Expected TipJarScreen.kt to exist", file.exists())
        return file.readText()
    }

    @Test
    fun tipJarGridColumns_scalesAcrossPhoneTabletAndDesktop() {
        assertEquals(1, tipJarGridColumns(360f))
        assertEquals(1, tipJarGridColumns(599.9f))
        assertEquals(2, tipJarGridColumns(600f))
        assertEquals(2, tipJarGridColumns(999.9f))
        assertEquals(3, tipJarGridColumns(1000f))
        assertEquals(3, tipJarGridColumns(1440f))
    }

    @Test
    fun tipJarScreen_includesSevenOfficialTiersSevenProShowcaseCardsAndLegalActions() {
        val source = readTipJarScreenSource()

        // Section 1 & Phase V-4 invariants
        assertTrue("Must use BoxWithConstraints", source.contains("BoxWithConstraints"))
        assertTrue("Must render static R.drawable.kurozora_logo", source.contains("R.drawable.kurozora_logo"))
        assertTrue("Must render R.drawable.ic_badge_early_supporter", source.contains("R.drawable.ic_badge_early_supporter"))
        assertTrue("Must render R.drawable.ic_badge_pro", source.contains("R.drawable.ic_badge_pro"))
        assertTrue("Must support appState.isCurrentUserPro status", source.contains("appState.isCurrentUserPro"))
        assertFalse("Must not use fixed 230.dp cards", source.contains("230.dp"))
        assertFalse("Must not use FlowRow", source.contains("FlowRow"))
        assertFalse("Must not gate on IS_PLAY_STORE_BUILD", source.contains("IS_PLAY_STORE_BUILD"))
        assertTrue("Must use ExternalLinkUtils.openExternalUrl", source.contains("ExternalLinkUtils.openExternalUrl"))

        // Section 2: 7 official horizontal tip tier rows & pricing pills
        listOf(
            "R.string.tip_tier_wolf_title",
            "R.string.tip_tier_wolf_desc",
            "R.string.tip_tier_tiger_title",
            "R.string.tip_tier_tiger_desc",
            "R.string.tip_tier_demon_title",
            "R.string.tip_tier_demon_desc",
            "R.string.tip_tier_dragon_title",
            "R.string.tip_tier_dragon_desc",
            "R.string.tip_tier_god_title",
            "R.string.tip_tier_god_desc",
            "R.string.tip_tier_extraterrestrial_title",
            "R.string.tip_tier_extraterrestrial_desc",
            "R.string.tip_tier_eternal_title",
            "R.string.tip_tier_eternal_desc",
            "priceOf(TipTier.WOLF)",
            "priceOf(TipTier.ETERNAL)",
            "PurchaseStoreViewModel",
            "🐺",
            "🐯",
            "👺",
            "🐲",
            "🙏",
            "👽",
            "♾️",
        ).forEach { token ->
            assertTrue("Missing tip tier token '$token' in TipJarScreen.kt", source.contains(token))
        }
        // Prices come from Google Play in the user's currency; Startup Chimes is iOS-only (plan §11/6).
        assertFalse("Hard-coded dollar prices must not return", Regex("""\$\d""").containsMatchIn(source))
        assertFalse("Startup Chimes does not exist on Android", source.contains("chimes"))

        // Section 3: All 7 official Pro showcase cards & remote artworks
        listOf(
            "R.string.tip_jar_pro_features_title",
            "R.string.tip_jar_pro_features_subtitle",
            "R.string.plus_feat_icons_title",
            "R.string.plus_feat_gif_title",
            "R.string.plus_feat_username_title",
            "R.string.tip_jar_feat_chars_title",
            "R.string.tip_jar_feat_chars_desc",
            "R.string.tip_jar_feat_pro_badge_title",
            "R.string.tip_jar_feat_pro_badge_desc",
            "R.string.plus_feat_support_title",
            "gifs.png",
            "username.jpg",
            "character_count_500.jpg",
            "pro_badge.jpg",
            "support.jpg",
        ).forEach { token ->
            assertTrue("Missing Pro showcase token '$token' in TipJarScreen.kt", source.contains(token))
        }

        // Section 4: Restore Purchase, Legal Disclaimer, inline Terms & Privacy routes
        listOf(
            "R.string.plus_restore_purchase",
            "R.string.tip_jar_legal_disclaimer",
            "R.string.plus_legal_and",
            "R.string.settings_about_terms_of_use",
            "R.string.settings_about_privacy_policy",
            "/legal/terms-of-use",
            "/legal/privacy-policy",
            "/sign-in",
            "syncPurchases()",
        ).forEach { token ->
            assertTrue("Missing footer/legal token '$token' in TipJarScreen.kt", source.contains(token))
        }
        assertFalse("Tips must not be sent to the website", source.contains("\"https://kurozora.app/tip-jar\""))
    }

    @Test
    fun tipJarScreen_allReferencedLocalDrawablesExistOnDisk() {
        val source = readTipJarScreenSource()
        val resRoot = findMainRoot().resolve("res")
        val existingBaseNames = listOf("drawable", "drawable-nodpi")
            .flatMap { dir -> resRoot.resolve(dir).listFiles()?.map { it.nameWithoutExtension }.orEmpty() }
            .toSet()

        val codeWithoutComments = source
            .replace(Regex("""/\*.*?\*/""", setOf(RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""//.*"""), "")

        val referencedDrawables = Regex("""R\.drawable\.([a-z0-9_]+)""")
            .findAll(codeWithoutComments)
            .map { it.groupValues[1] }
            .toSet()

        assertTrue("Expected at least 12 ic_app_* drawables", referencedDrawables.count { it.startsWith("ic_app_") } >= 12)
        assertTrue("Expected kurozora_logo", referencedDrawables.contains("kurozora_logo"))
        assertTrue("Expected ic_badge_pro", referencedDrawables.contains("ic_badge_pro"))
        assertTrue("Expected ic_badge_early_supporter", referencedDrawables.contains("ic_badge_early_supporter"))

        referencedDrawables.forEach { drawableName ->
            assertTrue(
                "Referenced drawable '$drawableName' missing in res/drawable* directories",
                existingBaseNames.contains(drawableName),
            )
        }
    }

    @Test
    fun allSevenLocales_haveExactKeyAndPlaceholderParityForTipJarStrings() {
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
                assertTrue("Duplicate key '$key' in $dir/strings.xml", !entries.containsKey(key))
                assertTrue("Blank value for '$key' in $dir/strings.xml", value.isNotEmpty())
                entries[key] = value
            }
            parsed[dir] = entries
        }

        val requiredTipJarKeys = listOf(
            "tip_jar_title",
            "tip_jar_pro_unlock_badge",
            "tip_jar_pro_active_badge",
            "tip_jar_story_team",
            "tip_jar_story_support",
            "tip_jar_story_unlock_pro",
            "tip_tier_wolf_title",
            "tip_tier_wolf_desc",
            "tip_tier_tiger_title",
            "tip_tier_tiger_desc",
            "tip_tier_demon_title",
            "tip_tier_demon_desc",
            "tip_tier_dragon_title",
            "tip_tier_dragon_desc",
            "tip_tier_god_title",
            "tip_tier_god_desc",
            "tip_tier_extraterrestrial_title",
            "tip_tier_extraterrestrial_desc",
            "tip_tier_eternal_title",
            "tip_tier_eternal_desc",
            "tip_jar_pro_features_title",
            "tip_jar_pro_features_subtitle",
            "tip_jar_feat_chars_title",
            "tip_jar_feat_chars_desc",
            "tip_jar_feat_pro_badge_title",
            "tip_jar_feat_pro_badge_desc",
            "tip_jar_legal_disclaimer",
            "settings_tip_jar_subtitle",
        )

        val placeholderRegex = Regex("""%\d+\$[sd]""")
        val englishMap = parsed["values"]!!

        localeDirs.forEach { dir ->
            val localeMap = parsed[dir]!!
            assertEquals("Missing keys in $dir", emptySet<String>(), englishMap.keys - localeMap.keys)
            assertEquals("Extra keys in $dir", emptySet<String>(), localeMap.keys - englishMap.keys)

            requiredTipJarKeys.forEach { key ->
                assertTrue("Missing required Tip Jar key '$key' in $dir", localeMap.containsKey(key))
                val enPlaceholders = placeholderRegex.findAll(englishMap[key]!!).map { it.value }.toSet()
                val locPlaceholders = placeholderRegex.findAll(localeMap[key]!!).map { it.value }.toSet()
                assertEquals("Placeholder mismatch for '$key' in $dir", enPlaceholders, locPlaceholders)
            }
        }
    }
}
