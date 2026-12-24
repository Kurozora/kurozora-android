package app.kurozora

import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.filterSettingsSearch
import app.kurozora.test.ResourceStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase BB Verification Suite:
 * 1. Settings search index excludes Scrobble, Discord Rich Presence, and Create Custom Theme.
 * 2. Static source audit confirms UI & Router removal while preserving About screen's Discord link.
 * 3. All 7 locale `strings.xml` files have exact key & placeholder parity, omit removed tracking/RPC
 *    keys, and align `plus_feat_themes_desc` without advertising a custom theme studio.
 */
class PhaseBBScrobbleDiscordAndCustomThemeHideTest {

    private fun findMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    // -------------------------------------------------------------------------
    // 1. Settings Search Index Exclusion Checks
    // -------------------------------------------------------------------------

    @Test
    fun settingsSearchIndex_excludesScrobbleDiscordRichPresenceAndCreateCustomTheme() {
        listOf(true, false).forEach { isAuthenticated ->
            val index = buildSettingsSearchIndex(isAuthenticated = isAuthenticated)
            assertTrue("Expected non-empty settings search index", index.isNotEmpty())

            val forbiddenTerms = listOf(
                "scrobble",
                "discord",
                "rich presence",
                "rpc",
                "create custom theme",
            )

            index.forEach { entry ->
                assertFalse(
                    "Disallowed APPEARANCE_CREATE_THEME key found in search index",
                    entry.key == SettingsPrefKeys.APPEARANCE_CREATE_THEME,
                )
                val combined = buildString {
                    append(entry.key)
                    append(' ')
                    append(entry.title(ResourceStrings.English))
                    append(' ')
                    append(entry.subtitle(ResourceStrings.English))
                    append(' ')
                    append(entry.groupTitle(ResourceStrings.English))
                    append(' ')
                    append(entry.keywords.joinToString(" "))
                }.lowercase()

                forbiddenTerms.forEach { term ->
                    assertFalse(
                        "Found disallowed term '$term' in settings search entry '${entry.key}' (isAuthenticated=$isAuthenticated)",
                        combined.contains(term),
                    )
                }
            }

            listOf("scrobble", "discord", "rich presence", "rpc", "Create Custom Theme").forEach { query ->
                val hits = filterSettingsSearch(index, query, ResourceStrings.English)
                assertTrue(
                    "Expected zero search hits for '$query' (isAuthenticated=$isAuthenticated), found: ${hits.map { it.key }}",
                    hits.isEmpty(),
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. Static Source Audit (Settings, Theme Store, Router, About)
    // -------------------------------------------------------------------------

    @Test
    fun staticSourceAudit_hidesScrobbleDiscordAndCustomThemeWhilePreservingAboutDiscord() {
        val javaRoot = File(findMainRoot(), "java/app/kurozora")

        // SettingsSubScreens.kt
        val settingsSubScreens = File(javaRoot, "ui/screens/profile/settings/SettingsSubScreens.kt").readText()
        listOf(
            "settings_group_tracking_rpc",
            "ACCOUNT_SCROBBLE_THRESHOLD",
            "ACCOUNT_DISCORD_RPC",
            "APPEARANCE_CREATE_THEME",
            "/theme-store/create",
        ).forEach { token ->
            assertFalse(
                "SettingsSubScreens.kt must not contain '$token'",
                settingsSubScreens.contains(token),
            )
        }

        // ThemeStoreContent.kt -> isolate ThemeStoreScreen function body
        val themeStoreContent = File(javaRoot, "ui/screens/profile/settings/ThemeStoreContent.kt").readText()
        val themeStoreScreenStart = themeStoreContent.indexOf("fun ThemeStoreScreen(")
        val themeStoreCreateStart = themeStoreContent.indexOf("fun ThemeStoreCreateScreen(")
        assertTrue("Expected fun ThemeStoreScreen in ThemeStoreContent.kt", themeStoreScreenStart >= 0)
        assertTrue(
            "Expected ThemeStoreCreateScreen to remain compiled after ThemeStoreScreen",
            themeStoreCreateStart > themeStoreScreenStart,
        )
        val themeStoreScreenSection = themeStoreContent.substring(themeStoreScreenStart, themeStoreCreateStart)
        assertFalse(
            "ThemeStoreScreen must not navigate to '/theme-store/create'",
            themeStoreScreenSection.contains("/theme-store/create"),
        )
        assertFalse(
            "ThemeStoreScreen must not display R.string.theme_store_create",
            themeStoreScreenSection.contains("theme_store_create"),
        )

        // KurozoraRouter.kt
        val routerSource = File(javaRoot, "ui/navigation/KurozoraRouter.kt").readText()
        assertFalse(
            "KurozoraRouter.kt must not reference ThemeStoreCreateScreen",
            routerSource.contains("ThemeStoreCreateScreen"),
        )

        // AboutScreen.kt MUST still preserve the community Discord link & brand icon
        val aboutSource = File(javaRoot, "ui/screens/profile/settings/AboutScreen.kt").readText()
        assertTrue("AboutScreen.kt must preserve community Discord link", aboutSource.contains("\"Discord\""))
        assertTrue("AboutScreen.kt must preserve ic_brand_discord", aboutSource.contains("ic_brand_discord"))
    }

    // -------------------------------------------------------------------------
    // 3. 7-Locale strings.xml Key Parity, Removed Keys & Copy Alignment
    // -------------------------------------------------------------------------

    @Test
    fun allSevenLocales_haveExactKeyParityAndExcludeRemovedTrackingRpcStrings() {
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

        val removedKeys = listOf(
            "settings_group_tracking_rpc",
            "settings_scrobble_threshold",
            "settings_scrobble_threshold_sub",
            "settings_discord_rpc",
            "settings_discord_rpc_sub",
        )
        val placeholderRegex = Regex("""%\d+\$[sd]""")
        val englishMap = parsed["values"]!!

        localeDirs.forEach { dir ->
            val localeMap = parsed[dir]!!
            assertEquals("Missing keys in $dir", emptySet<String>(), englishMap.keys - localeMap.keys)
            assertEquals("Extra keys in $dir", emptySet<String>(), localeMap.keys - englishMap.keys)

            removedKeys.forEach { removed ->
                assertFalse(
                    "Removed key '$removed' must not exist in $dir/strings.xml",
                    localeMap.containsKey(removed),
                )
            }

            englishMap.forEach { (key, enValue) ->
                val enPlaceholders = placeholderRegex.findAll(enValue).map { it.value }.toSet()
                val locPlaceholders = placeholderRegex.findAll(localeMap[key]!!).map { it.value }.toSet()
                assertEquals("Placeholder mismatch for '$key' in $dir", enPlaceholders, locPlaceholders)
            }

            val themesDesc = localeMap["plus_feat_themes_desc"].orEmpty()
            assertTrue("Expected non-empty plus_feat_themes_desc in $dir", themesDesc.isNotBlank())
            listOf("studio", "stüdyo", "スタジオ", "استوديو", "estudio").forEach { studioToken ->
                assertFalse(
                    "plus_feat_themes_desc in $dir must not advertise a theme studio ('$studioToken'): $themesDesc",
                    themesDesc.contains(studioToken, ignoreCase = true),
                )
            }
        }
    }
}
