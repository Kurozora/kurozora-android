package app.kurozora

import app.kurozora.ui.screens.subscription.kurozoraPlusGridColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase W-3 Verification Suite:
 * 1. Responsive Kurozora+ 10-card showcase grid breakpoints (`kurozoraPlusGridColumns`).
 * 2. All 10 official feature showcase cards, 3 official tier rows (`one_month.jpg`, `six_months.jpg`,
 *    `twelve_months.jpg`), Restore Purchase, Legal Disclaimer, and `/legal/terms-of-use` +
 *    `/legal/privacy-policy` navigation routes.
 * 3. Existence on disk of every `ic_app_*`, `badge_sub_*`, and `kurozora_logo` drawable referenced
 *    in `KurozoraPlusScreen.kt`.
 * 4. 7-locale XML key and placeholder parity across `values`, `values-tr`, `values-ja`,
 *    `values-es`, `values-de`, `values-fr`, and `values-ar`.
 * 5. Preservation of `PhaseV4ThemesAuthSupportTest` structural invariants.
 */
class PhaseW3KurozoraPlusTest {

    private fun findMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun readPlusScreenSource(): String {
        val file = File(findMainRoot(), "java/app/kurozora/ui/screens/subscription/KurozoraPlusScreen.kt")
        assertTrue("Expected KurozoraPlusScreen.kt to exist", file.exists())
        return file.readText()
    }

    @Test
    fun kurozoraPlusGridColumns_scalesAcrossPhoneTabletAndDesktop() {
        assertEquals(1, kurozoraPlusGridColumns(360f))
        assertEquals(1, kurozoraPlusGridColumns(599.9f))
        assertEquals(2, kurozoraPlusGridColumns(600f))
        assertEquals(2, kurozoraPlusGridColumns(999.9f))
        assertEquals(3, kurozoraPlusGridColumns(1000f))
        assertEquals(3, kurozoraPlusGridColumns(1440f))
    }

    @Test
    fun kurozoraPlusScreen_includesThreeOfficialTiersTenShowcaseCardsAndLegalActions() {
        val source = readPlusScreenSource()

        // Section 1 & Phase V-4 invariants
        assertTrue("Must use BoxWithConstraints", source.contains("BoxWithConstraints"))
        assertTrue("Must render static R.drawable.kurozora_logo", source.contains("R.drawable.kurozora_logo"))
        assertFalse("Must not use fixed 240.dp cards", source.contains("240.dp"))
        assertFalse("Must not use FlowRow", source.contains("FlowRow"))
        assertTrue("Must use ExternalLinkUtils.openExternalUrl", source.contains("ExternalLinkUtils.openExternalUrl"))

        // Section 2: 3 official horizontal tier rows & pricing pills
        listOf(
            "R.drawable.iap_one_month",
            "R.drawable.iap_six_months",
            "R.drawable.iap_twelve_months",
            "R.string.plus_tier_title_fmt",
            "R.string.plus_price_monthly_fmt",
            "R.string.plus_price_six_months_fmt",
            "R.string.plus_price_yearly_fmt",
            "plusPlanPricing(",
            "PurchaseStoreViewModel",
        ).forEach { token ->
            assertTrue("Missing tier token '$token' in KurozoraPlusScreen.kt", source.contains(token))
        }
        // Prices come from Google Play in the user's currency; Startup Chimes is iOS-only (plan §11/6).
        assertFalse("Hard-coded dollar prices must not return", Regex("""\$\d""").containsMatchIn(source))
        assertFalse("Startup Chimes does not exist on Android", source.contains("chimes"))

        // Section 3: All 10 official showcase cards & 7 remote artworks
        listOf(
            "R.string.plus_feat_linking_title",
            "R.string.plus_feat_linking_desc",
            "R.string.plus_feat_ical_title",
            "R.string.plus_feat_ical_desc",
            "R.string.plus_feat_themes_title",
            "R.string.plus_feat_themes_desc",
            "R.string.plus_feat_icons_title",
            "R.string.plus_feat_icons_desc",
            "R.string.plus_feat_gif_title",
            "R.string.plus_feat_gif_desc",
            "R.string.plus_feat_username_title",
            "R.string.plus_feat_username_desc",
            "R.string.plus_feat_chars_title",
            "R.string.plus_feat_chars_desc",
            "R.string.plus_feat_badge_title",
            "R.string.plus_feat_badge_desc",
            "R.string.plus_feat_support_title",
            "R.string.plus_feat_support_desc",
            "unified_anime_linking.png",
            "reminders.png",
            "gifs.png",
            "username.jpg",
            "character_count_1000.jpg",
            "support.jpg",
        ).forEach { token ->
            assertTrue("Missing showcase token '$token' in KurozoraPlusScreen.kt", source.contains(token))
        }

        // Section 4: Restore Purchase, Legal Disclaimer, inline Terms & Privacy routes
        listOf(
            "R.string.plus_restore_purchase",
            "R.string.plus_legal_disclaimer",
            "R.string.plus_legal_and",
            "R.string.settings_about_terms_of_use",
            "R.string.settings_about_privacy_policy",
            "/legal/terms-of-use",
            "/legal/privacy-policy",
            "/sign-in",
            "syncPurchases()",
        ).forEach { token ->
            assertTrue("Missing footer/legal token '$token' in KurozoraPlusScreen.kt", source.contains(token))
        }
        assertFalse("Purchases must not be sent to the website", source.contains("\"https://kurozora.app/kurozora-plus\""))
    }

    @Test
    fun kurozoraPlusScreen_allReferencedLocalDrawablesExistOnDisk() {
        val source = readPlusScreenSource()
        val drawableNodpi = File(findMainRoot(), "res/drawable-nodpi")
        assertTrue("Expected drawable-nodpi directory to exist", drawableNodpi.exists())

        val existingBaseNames = drawableNodpi.listFiles()
            ?.map { it.nameWithoutExtension }
            ?.toSet()
            .orEmpty()

        val codeWithoutComments = source
            .replace(Regex("""/\*.*?\*/""", setOf(RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""//.*"""), "")

        val referencedDrawables = Regex("""R\.drawable\.([a-z0-9_]+)""")
            .findAll(codeWithoutComments)
            .map { it.groupValues[1] }
            .toSet()

        assertTrue("Expected at least 12 ic_app_* drawables", referencedDrawables.count { it.startsWith("ic_app_") } >= 12)
        assertTrue("Expected iap_one_month", referencedDrawables.contains("iap_one_month"))
        assertTrue("Expected iap_six_months", referencedDrawables.contains("iap_six_months"))
        assertTrue("Expected iap_twelve_months", referencedDrawables.contains("iap_twelve_months"))
        assertTrue("Expected badge_sub_1_month", referencedDrawables.contains("badge_sub_1_month"))
        assertTrue("Expected badge_sub_9_months", referencedDrawables.contains("badge_sub_9_months"))
        assertTrue("Expected badge_sub_24_months", referencedDrawables.contains("badge_sub_24_months"))
        assertTrue("Expected kurozora_logo", referencedDrawables.contains("kurozora_logo"))

        referencedDrawables.forEach { drawableName ->
            assertTrue(
                "Referenced drawable '$drawableName' missing in res/drawable-nodpi/",
                existingBaseNames.contains(drawableName),
            )
        }
    }

    @Test
    fun allSevenLocales_haveExactKeyAndPlaceholderParityForKurozoraPlusStrings() {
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

        val requiredPlusKeys = listOf(
            "plus_hero_title",
            "plus_hero_desc",
            "plus_plan_1m",
            "plus_plan_6m",
            "plus_plan_12m",
            "plus_tier_title_fmt",
            "plus_price_monthly_fmt",
            "plus_price_six_months_fmt",
            "plus_price_yearly_fmt",
            "plus_monthly_savings_fmt",
            "plus_feat_linking_title",
            "plus_feat_linking_desc",
            "plus_feat_ical_title",
            "plus_feat_ical_desc",
            "plus_feat_themes_title",
            "plus_feat_themes_desc",
            "plus_feat_icons_title",
            "plus_feat_icons_desc",
            "plus_feat_gif_title",
            "plus_feat_gif_desc",
            "plus_feat_username_title",
            "plus_feat_username_desc",
            "plus_feat_chars_title",
            "plus_feat_chars_desc",
            "plus_feat_badge_title",
            "plus_feat_badge_desc",
            "plus_feat_support_title",
            "plus_feat_support_desc",
            "plus_restore_purchase",
            "plus_legal_disclaimer",
            "plus_legal_and",
            "settings_about_terms_of_use",
            "settings_about_privacy_policy",
        )

        val placeholderRegex = Regex("""%\d+\$[sd]""")
        val englishMap = parsed["values"]!!

        localeDirs.forEach { dir ->
            val localeMap = parsed[dir]!!
            assertEquals("Missing keys in $dir", emptySet<String>(), englishMap.keys - localeMap.keys)
            assertEquals("Extra keys in $dir", emptySet<String>(), localeMap.keys - englishMap.keys)

            requiredPlusKeys.forEach { key ->
                assertTrue("Missing required Kurozora+ key '$key' in $dir", localeMap.containsKey(key))
                val enPlaceholders = placeholderRegex.findAll(englishMap[key]!!).map { it.value }.toSet()
                val locPlaceholders = placeholderRegex.findAll(localeMap[key]!!).map { it.value }.toSet()
                assertEquals("Placeholder mismatch for '$key' in $dir", enPlaceholders, locPlaceholders)
            }
        }
    }
}
