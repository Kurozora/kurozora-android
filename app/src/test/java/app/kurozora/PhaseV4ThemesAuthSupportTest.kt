package app.kurozora

import androidx.compose.ui.graphics.Color
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.themeStoreGridColumns
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.theme.app.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Phase V-4 Verification Suite:
 * 1. Responsive Theme Store grid columns (`themeStoreGridColumns`).
 * 2. Custom Theme Studio state engine (`applyCustomThemeBase`, `updateCustomThemeName`,
 *    `setCustomThemeLightMode`, `resetCustomTheme`, `exportCustomThemeKzJson` round-trip).
 * 3. Static verification of Theme Store cleanup, Custom Theme Studio HSV/HEX/export,
 *    Auth screen cleanup, and responsive Kurozora+ / Tip Jar redesigns.
 */
class PhaseV4ThemesAuthSupportTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun findMainJavaRoot(): File =
        listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }

    // -------------------------------------------------------------------------
    // 1. themeStoreGridColumns Breakpoints
    // -------------------------------------------------------------------------

    @Test
    fun themeStoreGridColumns_scalesAcrossPhoneTabletAndDesktop() {
        assertEquals(1, themeStoreGridColumns(360f))
        assertEquals(1, themeStoreGridColumns(599f))
        assertEquals(2, themeStoreGridColumns(600f))
        assertEquals(2, themeStoreGridColumns(1099f))
        assertEquals(3, themeStoreGridColumns(1100f))
        assertEquals(3, themeStoreGridColumns(1440f))
    }

    // -------------------------------------------------------------------------
    // 2. Custom Theme Studio State, Persistence & .kztheme Round-Trip
    // -------------------------------------------------------------------------

    @Test
    fun customThemeStudio_baseLightModeNameResetAndKzThemeExportRoundTrip() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val appState = KurozoraAppState(settingsManager = settingsManager)

        // Apply Sakura preset as base
        appState.applyCustomThemeBase(KurozoraThemes.Sakura)
        assertEquals("custom", appState.currentTheme.id)
        assertEquals("custom", appState.customThemeTokens.id)
        assertEquals(KurozoraThemes.Sakura.tint, appState.customThemeTokens.tint)
        assertEquals(KurozoraThemes.Sakura.bgPrimary, appState.customThemeTokens.bgPrimary)

        // Rename custom theme
        appState.updateCustomThemeName("Sakura Sunset")
        assertEquals("Sakura Sunset", appState.customThemeTokens.name)
        assertEquals("Sakura Sunset", appState.currentTheme.name)

        // Switch to Light Mode while preserving custom tint
        val chosenTint = Color(0xFF8B5CF6)
        appState.updateCustomThemeColor("tint", chosenTint)
        appState.setCustomThemeLightMode(true)
        assertTrue(appState.customThemeTokens.isLight)
        assertEquals(chosenTint, appState.customThemeTokens.tint)
        assertEquals(KurozoraThemes.DayLight.bgPrimary, appState.customThemeTokens.bgPrimary)

        // Switch back to Dark Mode while preserving custom tint
        appState.setCustomThemeLightMode(false)
        assertFalse(appState.customThemeTokens.isLight)
        assertEquals(chosenTint, appState.customThemeTokens.tint)
        assertEquals(KurozoraThemes.KurozoraDefault.bgPrimary, appState.customThemeTokens.bgPrimary)

        // Export .kztheme JSON and verify schema + parseKzThemeBytes round-trip
        val exportedJson = appState.exportCustomThemeKzJson()
        val parsedObj = Json.parseToJsonElement(exportedJson).jsonObject
        assertEquals("Sakura Sunset", parsedObj["name"]?.jsonPrimitive?.content)
        assertEquals("#8B5CF6", parsedObj["uiTintColor"]?.jsonPrimitive?.content)
        assertEquals("#353A50", parsedObj["globalBackgroundColor"]?.jsonPrimitive?.content)
        assertEquals("#454F63", parsedObj["tableViewCellBackgroundColor"]?.jsonPrimitive?.content)
        assertEquals("#667286", parsedObj["bgTertiary"]?.jsonPrimitive?.content)
        assertEquals("#EEEEEE", parsedObj["globalTextColor"]?.jsonPrimitive?.content)
        assertEquals("#AFAFAF", parsedObj["subTextColor"]?.jsonPrimitive?.content)
        assertEquals(false, parsedObj["isLight"]?.jsonPrimitive?.boolean)

        val vm = mainDispatcherRule.track(SettingsViewModel(KurozoraKit.mock { latencyMs = 0L }, settingsManager = settingsManager))
        val dummyAppTheme = AppTheme(
            id = "999",
            type = "app-themes",
            href = "/v1/theme-store/999",
            attributes = AppTheme.Attributes(name = "Sakura Sunset", version = "1.0", downloadCount = 1),
        )
        val roundTripped = vm.parseKzThemeBytes(dummyAppTheme, exportedJson.toByteArray())
        assertNotNull("Exported .kztheme JSON must parse cleanly via parseKzThemeBytes", roundTripped)
        assertEquals(chosenTint, roundTripped!!.tint)
        assertEquals(KurozoraThemes.KurozoraDefault.bgPrimary, roundTripped.bgPrimary)
        assertEquals(KurozoraThemes.KurozoraDefault.bgSecondary, roundTripped.bgSecondary)
        assertEquals(KurozoraThemes.KurozoraDefault.bgTertiary, roundTripped.bgTertiary)
        assertEquals(KurozoraThemes.KurozoraDefault.textPrimary, roundTripped.textPrimary)
        assertEquals(KurozoraThemes.KurozoraDefault.textSecondary, roundTripped.textSecondary)

        // Persistence across simulated cold restart
        val restarted = KurozoraAppState(settingsManager = SettingsManager(store))
        assertEquals("custom", restarted.currentTheme.id)
        assertEquals("Sakura Sunset", restarted.customThemeTokens.name)
        assertEquals(chosenTint, restarted.customThemeTokens.tint)

        // Reset custom theme restores default and switches active theme to KurozoraDefault
        restarted.resetCustomTheme()
        assertEquals(KurozoraThemes.KurozoraDefault.id, restarted.currentTheme.id)
        assertEquals("custom", restarted.customThemeTokens.id)
        assertEquals("Custom Theme", restarted.customThemeTokens.name)
        assertEquals(KurozoraThemes.KurozoraDefault.tint, restarted.customThemeTokens.tint)
    }

    // -------------------------------------------------------------------------
    // 3. Static Verification of Theme Store, Auth, Kurozora+ & Tip Jar
    // -------------------------------------------------------------------------

    @Test
    fun themeStoreContent_removesLetterFilterAndPresetsAndUsesResponsiveGridAndHsvStudio() {
        val file = File(findMainJavaRoot(), "app/kurozora/ui/screens/profile/settings/ThemeStoreContent.kt")
        assertTrue("Expected ThemeStoreContent.kt", file.exists())
        val text = file.readText()

        // Removed A-Z filter and Built-In Presets from ThemeStoreScreen
        assertFalse("ThemeStoreContent must not contain A-Z letter filter", text.contains("selectLetter"))
        assertFalse("ThemeStoreContent must not contain A-Z range", text.contains("'A'..'Z'"))
        assertFalse("ThemeStoreContent must not render Built-In Presets", text.contains("state.presetThemes"))
        assertFalse("ThemeStoreContent must not contain private ThemeStoreCard", text.contains("fun ThemeStoreCard("))
        assertFalse("ThemeStoreContent must not reference theme_store_builtin", text.contains("theme_store_builtin"))

        // Responsive LazyVerticalGrid with themeStoreGridColumns
        assertTrue("ThemeStoreScreen must use LazyVerticalGrid", text.contains("LazyVerticalGrid"))
        assertTrue("ThemeStoreScreen must use themeStoreGridColumns", text.contains("themeStoreGridColumns"))
        assertTrue("ThemeStoreScreen must render AppThemeCard", text.contains("AppThemeCard("))

        // Upgraded Custom Theme Studio: HSV Canvas, HEX input, .kztheme export, ExternalLinkUtils
        assertTrue("Color picker must include Canvas for HSV picker", text.contains("Canvas("))
        assertTrue("Color picker must support detectDragGestures", text.contains("detectDragGestures"))
        assertTrue("Color picker must support detectTapGestures", text.contains("detectTapGestures"))
        assertTrue("Color picker must include editable HEX input", text.contains("theme_picker_hex"))
        assertTrue("Studio must export .kztheme JSON", text.contains("exportCustomThemeKzJson"))
        assertTrue("Footer links must use ExternalLinkUtils.openExternalUrl", text.contains("ExternalLinkUtils.openExternalUrl"))
    }

    @Test
    fun authScreens_removeRememberMePlayfulStringsAndAppleStub() {
        val root = findMainJavaRoot()
        val authScreen = File(root, "app/kurozora/ui/screens/auth/AuthScreen.kt").readText()
        val authState = File(root, "app/kurozora/ui/screens/auth/AuthState.kt").readText()
        val authVm = File(root, "app/kurozora/ui/screens/auth/AuthViewModel.kt").readText()

        assertFalse("AuthScreen must not show Remember me", authScreen.contains("Remember me", ignoreCase = true))
        assertFalse("AuthScreen must not contain OPEN SESAME", authScreen.contains("OPEN SESAME", ignoreCase = true))
        assertFalse("AuthScreen must not contain JOIN emoji CTA", authScreen.contains("JOIN 🤗"))
        assertFalse("AuthScreen must not contain Sign in with Apple stub", authScreen.contains("Sign in with Apple", ignoreCase = true))
        assertFalse("AuthScreen must not contain playful monkey emojis", authScreen.contains("🙈") || authScreen.contains("🙉"))
        assertTrue("AuthScreen footer must use ExternalLinkUtils.openExternalUrl", authScreen.contains("ExternalLinkUtils.openExternalUrl"))

        assertFalse("AuthState must not declare rememberMe", authState.contains("rememberMe"))
        assertFalse("AuthViewModel must not declare toggleRememberMe", authVm.contains("toggleRememberMe"))
    }

    @Test
    fun kurozoraPlusAndTipJar_useResponsiveBoxWithConstraintsAndStaticLogo() {
        val root = findMainJavaRoot()
        val plusText = File(root, "app/kurozora/ui/screens/subscription/KurozoraPlusScreen.kt").readText()
        val tipText = File(root, "app/kurozora/ui/screens/subscription/TipJarScreen.kt").readText()

        assertTrue("KurozoraPlusScreen must use BoxWithConstraints", plusText.contains("BoxWithConstraints"))
        assertTrue("KurozoraPlusScreen must render static R.drawable.kurozora_logo", plusText.contains("R.drawable.kurozora_logo"))
        assertFalse("KurozoraPlusScreen must not use fixed 240.dp cards", plusText.contains("240.dp"))
        assertFalse("KurozoraPlusScreen must not use FlowRow", plusText.contains("FlowRow"))
        assertTrue("KurozoraPlusScreen footer must use ExternalLinkUtils.openExternalUrl", plusText.contains("ExternalLinkUtils.openExternalUrl"))

        assertTrue("TipJarScreen must use BoxWithConstraints", tipText.contains("BoxWithConstraints"))
        assertTrue("TipJarScreen must render static R.drawable.kurozora_logo", tipText.contains("R.drawable.kurozora_logo"))
        assertTrue("TipJarScreen must render R.drawable.ic_badge_early_supporter", tipText.contains("R.drawable.ic_badge_early_supporter"))
        assertFalse("TipJarScreen must not use fixed 230.dp cards", tipText.contains("230.dp"))
        assertFalse("TipJarScreen must not use FlowRow", tipText.contains("FlowRow"))
        assertTrue("TipJarScreen footer must use ExternalLinkUtils.openExternalUrl", tipText.contains("ExternalLinkUtils.openExternalUrl"))
    }
}
