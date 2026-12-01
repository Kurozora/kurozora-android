package app.kurozora

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.R
import app.kurozora.ui.components.AppStatusBarItem
import app.kurozora.ui.components.AppStatusBarKind
import app.kurozora.ui.components.OfflineStatusBarColor
import app.kurozora.ui.components.resolveStatusBarColors
import app.kurozora.ui.screens.explore.ExploreViewModel
import app.kurozora.ui.screens.profile.settings.KurozoraSocialLinks
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.ui.theme.shouldUseLightSystemBarIcons
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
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

class PhaseU1UiAndIconsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun findResDir(): File =
        listOf(File("src/main/res"), File("app/src/main/res")).first { it.exists() }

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

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. TopBanner Offline Color Adapts to Active Theme Tint & Contrast
    // -------------------------------------------------------------------------

    @Test
    fun topBannerOfflineColor_adaptsToThemeTintAcrossDefaultCustomAndBrightThemes() {
        val offlineItem = AppStatusBarItem(
            message = "You are offline — changes will sync automatically",
            kind = AppStatusBarKind.OFFLINE,
        )

        // Default Kurozora orange (#FF9300)
        assertEquals(Color(0xFFFF9300), OfflineStatusBarColor)
        assertEquals(
            KurozoraThemes.KurozoraDefault.tint to KurozoraThemes.KurozoraDefault.btnTintedText,
            resolveStatusBarColors(offlineItem, KurozoraThemes.KurozoraDefault),
        )
        assertEquals(Color(0xFFFF9300), resolveStatusBarColors(offlineItem, KurozoraThemes.KurozoraDefault).first)
        assertFalse(shouldUseLightSystemBarIcons(OfflineStatusBarColor))

        // Custom dark accent theme (e.g. Royal Blue)
        val royalBlue = KurozoraThemes.KurozoraDefault.copy(
            id = "royal-blue",
            name = "Royal Blue",
            tint = Color(0xFF2563EB),
            btnTintedText = Color.White,
        )
        assertEquals(
            Color(0xFF2563EB) to Color.White,
            resolveStatusBarColors(offlineItem, royalBlue),
        )
        assertFalse(shouldUseLightSystemBarIcons(royalBlue.tint))

        // Brighter preset themes (Grass, Sky, Sakura) use their dark btnTintedText for contrast
        listOf(KurozoraThemes.Grass, KurozoraThemes.Sky, KurozoraThemes.Sakura).forEach { theme ->
            val (bg, fg) = resolveStatusBarColors(offlineItem, theme)
            assertEquals("Offline bg should match ${theme.name} tint", theme.tint, bg)
            assertEquals("Offline fg should match ${theme.name} btnTintedText", theme.btnTintedText, fg)
        }

        // ERROR and SUCCESS retain semantic colors + white content
        assertEquals(
            KurozoraThemes.Grass.dangerRed to Color.White,
            resolveStatusBarColors(AppStatusBarItem("Err", AppStatusBarKind.ERROR), KurozoraThemes.Grass),
        )
        assertEquals(
            KurozoraThemes.Grass.successGreen to Color.White,
            resolveStatusBarColors(AppStatusBarItem("Ok", AppStatusBarKind.SUCCESS), KurozoraThemes.Grass),
        )
    }

    // -------------------------------------------------------------------------
    // 2. Concise "Translate" Labels & Filter Strings Across All 7 Locales
    // -------------------------------------------------------------------------

    @Test
    fun allFiveTranslateKeys_resolveToConciseTranslateLabelAcrossAllSevenLocales() {
        val resDir = findResDir()
        val expectedTranslateByLocale = mapOf(
            "values" to "Translate",
            "values-tr" to "Çevir",
            "values-ja" to "翻訳",
            "values-es" to "Traducir",
            "values-de" to "Übersetzen",
            "values-fr" to "Traduire",
            "values-ar" to "ترجمة",
        )
        val translateKeys = listOf(
            "translate_post",
            "translate_reply",
            "translate_bio",
            "translate_entry",
            "translate_review",
        )
        val filterKeys = listOf(
            "explore_filter_genre",
            "explore_filter_theme",
            "action_clear_filter",
        )

        expectedTranslateByLocale.forEach { (dirName, expectedLabel) ->
            val strings = parseStringsXml(File(resDir, "$dirName/strings.xml"))
            translateKeys.forEach { key ->
                assertEquals(
                    "Expected concise label for '$key' in $dirName/strings.xml",
                    expectedLabel,
                    strings[key],
                )
            }
            filterKeys.forEach { key ->
                assertFalse(
                    "Expected non-blank '$key' in $dirName/strings.xml",
                    strings[key].isNullOrBlank(),
                )
            }
            // Existing translation helper keys remain intact
            assertFalse(strings["translate_show_original"].isNullOrBlank())
            assertFalse(strings["translate_translated_from"].isNullOrBlank())
            assertFalse(strings["translate_translating"].isNullOrBlank())
            assertFalse(strings["translate_downloading_model"].isNullOrBlank())
            assertFalse(strings["translate_unavailable_retry"].isNullOrBlank())
        }
    }

    // -------------------------------------------------------------------------
    // 3. ExploreViewModel Always Hydrates Full Genre / Theme Metadata
    // -------------------------------------------------------------------------

    @Test
    fun exploreViewModel_hydratesFullGenreAndThemeMetadataEvenWhenInitialFilterTitleProvided() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
        }
        val vm = ExploreViewModel(kit, ItemBatchFetcher(kit))
        try {
            // 1. Genre filter with initial filterTitle supplied via route query parameter
            vm.fetchExploreByIds(
                genreId = "1",
                filterTitle = "Action",
                forceRefresh = true,
            )
            awaitUntil { vm.uiState.value.genre != null }
            val genreState = vm.uiState.value
            assertNotNull("Genre metadata must hydrate even when filterTitle is provided", genreState.genre)
            assertEquals("1", genreState.genre?.id)
            assertEquals("Action", genreState.genre?.attributes?.name)
            assertEquals("#FF3B30", genreState.genre?.attributes?.backgroundColor1)
            assertEquals("#C70039", genreState.genre?.attributes?.backgroundColor2)
            assertFalse(genreState.genre?.attributes?.description.isNullOrBlank())

            // 2. Theme filter with initial filterTitle supplied via route query parameter
            vm.fetchExploreByIds(
                themeId = "1",
                filterTitle = "Time Travel",
                forceRefresh = true,
            )
            awaitUntil { vm.uiState.value.theme != null }
            val themeState = vm.uiState.value
            assertNotNull("Theme metadata must hydrate even when filterTitle is provided", themeState.theme)
            assertEquals("1", themeState.theme?.id)
            assertEquals("Time Travel", themeState.theme?.attributes?.name)
            assertEquals("#0A84FF", themeState.theme?.attributes?.backgroundColor1)
            assertEquals("#0040DD", themeState.theme?.attributes?.backgroundColor2)
            assertFalse(themeState.theme?.attributes?.description.isNullOrBlank())
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    // -------------------------------------------------------------------------
    // 4. AboutScreen Uses Authentic Brand VectorDrawables for Social Platforms
    // -------------------------------------------------------------------------

    @Test
    fun aboutScreenSocialLinks_useAuthenticBrandVectorDrawablesForAllSixPlatforms() {
        val byLabel = KurozoraSocialLinks.associateBy { it.label }

        // Website uses Material Language vector icon
        val website = byLabel["Website"]
        assertNotNull(website)
        assertNotNull(website?.icon)
        assertNull(website?.drawableRes)
        assertFalse("Instagram must be removed from KurozoraSocialLinks", byLabel.containsKey("Instagram"))

        // All 6 brand platforms use dedicated monochrome VectorDrawables (no fallback Material icons)
        val expectedDrawables = mapOf(
            "Discord" to R.drawable.ic_brand_discord,
            "GitHub" to R.drawable.ic_brand_github,
            "X / Twitter" to R.drawable.ic_brand_x,
            "Reddit" to R.drawable.ic_brand_reddit,
            "YouTube" to R.drawable.ic_brand_youtube,
            "Mastodon" to R.drawable.ic_brand_mastodon,
        )
        assertEquals(7, KurozoraSocialLinks.size)
        expectedDrawables.forEach { (label, expectedResId) ->
            val link = byLabel[label]
            assertNotNull("Missing social link '$label'", link)
            assertEquals("Expected authentic brand drawable for '$label'", expectedResId, link?.drawableRes)
            assertNull("Social link '$label' must not fall back to a generic Material icon", link?.icon)
        }

        // Verify the brand XML vector files exist in res/drawable and ic_brand_instagram.xml is removed
        val drawableDir = File(findResDir(), "drawable")
        assertFalse("ic_brand_instagram.xml must be removed", File(drawableDir, "ic_brand_instagram.xml").exists())
        listOf(
            "ic_brand_github.xml",
            "ic_brand_x.xml",
            "ic_brand_youtube.xml",
            "ic_brand_mastodon.xml",
        ).forEach { fileName ->
            val file = File(drawableDir, fileName)
            assertTrue("Missing vector drawable ${file.path}", file.exists())
            val xml = file.readText()
            assertTrue("Expected monochrome #FFFFFFFF fill in $fileName", xml.contains("#FFFFFFFF"))
        }
    }
}
