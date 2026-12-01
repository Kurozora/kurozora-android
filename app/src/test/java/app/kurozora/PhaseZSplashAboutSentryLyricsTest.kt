package app.kurozora

import app.kurozora.core.diagnostics.KurozoraSentry
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.screens.profile.settings.KurozoraSocialLinks
import app.kurozora.ui.screens.profile.settings.SettingsState
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase Z verification suite covering:
 * 1. AndroidX Core SplashScreen wiring (`themes.xml`, `splash_kurozora_logo.xml`, `AndroidManifest.xml`,
 *    `app/build.gradle.kts`, and dynamic user-theme background handoff in `MainActivity.kt`).
 * 2. Settings -> About cleanup (removed redundant rows, Instagram link/drawable, unused strings,
 *    and 100% 7-locale string key parity while preserving `settings_about_team` for `WelcomeScreen`).
 * 3. Sentry crash reporting opt-in default OFF across `SettingsManager`, `SettingsState`,
 *    and `KurozoraSentry.shouldInitializeSentry`.
 * 4. Expanded lyrics opaque `Surface` + `pointerInput(Unit)` touch-blocking and shell overlay hardening
 *    across `FullscreenLyricsOverlay`, `FloatingMusicPlayerBar`, and `GlobalSearchOverlay`.
 */
class PhaseZSplashAboutSentryLyricsTest {

    private fun findAppDir(): File =
        listOf(File("."), File("app")).first { File(it, "src/main").isDirectory }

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
    // 1. Splash Screen & Dynamic User Theme
    // -------------------------------------------------------------------------

    @Test
    fun splashScreen_wiresAndroidXCoreSplashScreenThemesDrawableManifestAndDynamicUserTheme() {
        val appDir = findAppDir()
        val mainDir = File(appDir, "src/main")

        // themes.xml defines Theme.Kurozora and Theme.Kurozora.Splash
        val themesFile = File(mainDir, "res/values/themes.xml")
        assertTrue("Missing res/values/themes.xml", themesFile.exists())
        val themesXml = themesFile.readText()
        assertTrue("themes.xml must define Theme.Kurozora", themesXml.contains("""name="Theme.Kurozora""""))
        assertTrue("themes.xml must define Theme.Kurozora.Splash", themesXml.contains("""name="Theme.Kurozora.Splash""""))
        assertTrue("themes.xml must reference @color/ic_launcher_background", themesXml.contains("@color/ic_launcher_background"))
        assertTrue("themes.xml must reference @drawable/splash_kurozora_logo", themesXml.contains("@drawable/splash_kurozora_logo"))
        assertTrue("themes.xml must set postSplashScreenTheme to @style/Theme.Kurozora", themesXml.contains("@style/Theme.Kurozora"))

        // splash_kurozora_logo.xml wraps @drawable/kurozora_logo with <inset
        val splashLogoFile = File(mainDir, "res/drawable/splash_kurozora_logo.xml")
        assertTrue("Missing res/drawable/splash_kurozora_logo.xml", splashLogoFile.exists())
        val splashLogoXml = splashLogoFile.readText()
        assertTrue("splash_kurozora_logo.xml must use <inset", splashLogoXml.contains("<inset"))
        assertTrue("splash_kurozora_logo.xml must wrap @drawable/kurozora_logo", splashLogoXml.contains("@drawable/kurozora_logo"))

        // AndroidManifest.xml uses @style/Theme.Kurozora and @style/Theme.Kurozora.Splash
        val manifestXml = File(mainDir, "AndroidManifest.xml").readText()
        assertTrue("AndroidManifest.xml must use @style/Theme.Kurozora", manifestXml.contains("""android:theme="@style/Theme.Kurozora""""))
        assertTrue("AndroidManifest.xml must use @style/Theme.Kurozora.Splash", manifestXml.contains("""android:theme="@style/Theme.Kurozora.Splash""""))

        // app/build.gradle.kts declares androidx.core:core-splashscreen
        val buildGradle = File(appDir, "build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must declare androidx.core:core-splashscreen", buildGradle.contains("androidx.core:core-splashscreen"))

        // MainActivity.kt installs splash screen, restores user theme, sets window background, and tints splash view
        val mainActivity = File(mainDir, "java/app/kurozora/ui/MainActivity.kt").readText()
        val installIdx = mainActivity.indexOf("installSplashScreen()")
        val superOnCreateIdx = mainActivity.indexOf("super.onCreate(savedInstanceState)")
        assertTrue("MainActivity.kt must invoke installSplashScreen()", installIdx >= 0)
        assertTrue("installSplashScreen() must be called before super.onCreate()", installIdx < superOnCreateIdx)
        assertTrue("MainActivity.kt must reference SettingsManager", mainActivity.contains("SettingsManager"))
        assertTrue("MainActivity.kt must restore selected theme via restoreSelectedTheme()", mainActivity.contains("restoreSelectedTheme()"))
        assertTrue("MainActivity.kt must set window background via window.setBackgroundDrawable", mainActivity.contains("window.setBackgroundDrawable("))
        assertTrue("MainActivity.kt must register setOnExitAnimationListener", mainActivity.contains("setOnExitAnimationListener"))
        assertTrue("MainActivity.kt must tint splash view background color", mainActivity.contains("splashViewProvider.view") && mainActivity.contains(".setBackgroundColor("))
    }

    // -------------------------------------------------------------------------
    // 2. Settings -> About Cleanup & 7-Locale String Parity
    // -------------------------------------------------------------------------

    @Test
    fun aboutScreenCleanup_removesRedundantRowsInstagramAndUnusedStringsWithFullLocaleParity() {
        val appDir = findAppDir()
        val mainDir = File(appDir, "src/main")
        val settingsDir = File(mainDir, "java/app/kurozora/ui/screens/profile/settings")

        val forbiddenTokens = listOf(
            "ABOUT_TEAM",
            "ABOUT_PROJECTS",
            "ABOUT_COMPARE",
            "ABOUT_PRESS_KIT",
            "\"Instagram\"",
        )
        listOf("AboutScreen.kt", "SettingsCategory.kt", "SettingsSearchScreen.kt").forEach { fileName ->
            val content = File(settingsDir, fileName).readText()
            forbiddenTokens.forEach { token ->
                assertFalse("$fileName must not contain $token", content.contains(token))
            }
        }

        // Remaining About rows stay intact
        val aboutScreen = File(settingsDir, "AboutScreen.kt").readText()
        listOf(
            "SettingsPrefKeys.ABOUT_PRIVACY_POLICY",
            "SettingsPrefKeys.ABOUT_TERMS_OF_USE",
            "SettingsPrefKeys.ABOUT_CONTACT",
            "SettingsPrefKeys.ABOUT_SERVER_STATUS",
            "SettingsPrefKeys.ABOUT_DEVELOPER_API",
        ).forEach { expected ->
            assertTrue("AboutScreen.kt must retain $expected", aboutScreen.contains(expected))
        }

        // ic_brand_instagram.xml is deleted
        assertFalse(
            "ic_brand_instagram.xml must be deleted",
            File(mainDir, "res/drawable/ic_brand_instagram.xml").exists(),
        )

        // KurozoraSocialLinks has Website + 6 non-Instagram brand platforms
        assertEquals(7, KurozoraSocialLinks.size)
        assertEquals(6, KurozoraSocialLinks.count { it.drawableRes != null })
        assertTrue(
            "Instagram must not be present in KurozoraSocialLinks",
            KurozoraSocialLinks.none { it.label.equals("Instagram", ignoreCase = true) },
        )
        val expectedPlatforms = setOf("Discord", "GitHub", "X / Twitter", "Reddit", "YouTube", "Mastodon")
        assertEquals(
            expectedPlatforms,
            KurozoraSocialLinks.filter { it.drawableRes != null }.map { it.label }.toSet(),
        )

        // Removed keys do not appear in Settings search index
        val removedKeys = setOf("about_team", "about_projects", "about_compare", "about_press_kit")
        listOf(true, false).forEach { isAuth ->
            val keys = buildSettingsSearchIndex(isAuthenticated = isAuth).map { it.key }.toSet()
            removedKeys.forEach { removed ->
                assertFalse("Search index (auth=$isAuth) must not contain $removed", removed in keys)
            }
        }

        // 7-locale strings.xml audit: settings_about_team preserved, 3 unused keys removed, 100% key parity
        val resDir = File(mainDir, "res")
        val locales = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val removedStringKeys = listOf(
            "settings_about_open_source",
            "settings_about_compare",
            "settings_about_press_kit",
        )
        val defaultStrings = parseStringsXml(File(resDir, "values/strings.xml"))
        locales.forEach { dir ->
            val strings = parseStringsXml(File(resDir, "$dir/strings.xml"))
            assertFalse(
                "settings_about_team must remain in $dir/strings.xml (used by WelcomeScreen)",
                strings["settings_about_team"].isNullOrBlank(),
            )
            removedStringKeys.forEach { key ->
                assertFalse("Unused string '$key' must be removed from $dir/strings.xml", strings.containsKey(key))
            }
            assertEquals(
                "Locale $dir/strings.xml must have 100% key parity with values/strings.xml",
                defaultStrings.keys,
                strings.keys,
            )
        }
    }

    // -------------------------------------------------------------------------
    // 3. Sentry Crash Reporting Opt-In Default OFF
    // -------------------------------------------------------------------------

    @Test
    fun sentryCrashReporting_defaultsOffAndGatesInitializationUntilExplicitOptIn() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val testDsn = "https://key@sentry.io/1"

        assertFalse("Fresh SettingsManager must default crash reporting to OFF", settingsManager.isCrashReportingEnabled())
        assertFalse("Default SettingsState.crashReportingEnabled must be false", SettingsState().crashReportingEnabled)
        assertFalse(
            "Sentry must not initialize until the user explicitly opts in",
            KurozoraSentry.shouldInitializeSentry(testDsn, settingsManager.isCrashReportingEnabled()),
        )

        settingsManager.setCrashReportingEnabled(true)
        assertTrue(settingsManager.isCrashReportingEnabled())
        assertTrue(
            "Sentry should initialize after explicit user opt-in",
            KurozoraSentry.shouldInitializeSentry(testDsn, settingsManager.isCrashReportingEnabled()),
        )

        settingsManager.setCrashReportingEnabled(false)
        assertFalse(settingsManager.isCrashReportingEnabled())
        assertFalse(KurozoraSentry.shouldInitializeSentry(testDsn, settingsManager.isCrashReportingEnabled()))
    }

    // -------------------------------------------------------------------------
    // 4. Expanded Lyrics & Shell Overlay Touch-Blocking
    // -------------------------------------------------------------------------

    @Test
    fun shellOverlays_blockTouchClickThroughAndRenderOpaqueLyricsSurface() {
        val appDir = findAppDir()
        val shellSource = File(appDir, "src/main/java/app/kurozora/ui/components/KurozoraShell.kt").readText()

        assertTrue(
            "KurozoraShell.kt must import androidx.compose.ui.input.pointer.pointerInput",
            shellSource.contains("import androidx.compose.ui.input.pointer.pointerInput"),
        )
        assertTrue(
            "KurozoraShell.kt must import androidx.compose.material3.Surface",
            shellSource.contains("import androidx.compose.material3.Surface"),
        )

        val globalSearchSection = shellSource
            .substringAfter("fun GlobalSearchOverlay(")
            .substringBefore("fun FloatingMusicPlayerBar(")
        assertFalse(
            "GlobalSearchOverlay must not rely on ineffective clickable(enabled = false)",
            globalSearchSection.contains(".clickable(enabled = false)"),
        )
        assertTrue(
            "GlobalSearchOverlay must consume background taps with pointerInput(Unit)",
            globalSearchSection.contains(".pointerInput(Unit) {}"),
        )

        val floatingBarSection = shellSource
            .substringAfter("fun FloatingMusicPlayerBar(")
            .substringBefore("fun FullscreenLyricsOverlay(")
        assertTrue(
            "FloatingMusicPlayerBar must block touch pass-through with pointerInput(Unit)",
            floatingBarSection.contains(".pointerInput(Unit) {}"),
        )

        val lyricsSection = shellSource
            .substringAfter("fun FullscreenLyricsOverlay(")
            .substringBefore("internal fun MusicStreamingService.brandIconRes()")
        assertTrue(
            "FullscreenLyricsOverlay must wrap root layout in an opaque Material 3 Surface",
            lyricsSection.contains("Surface(") && lyricsSection.contains("color = colors.bgPrimary"),
        )
        assertTrue(
            "FullscreenLyricsOverlay must block all underlying touches with pointerInput(Unit)",
            lyricsSection.contains(".pointerInput(Unit) {}"),
        )
    }
}
