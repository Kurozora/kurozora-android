package app.kurozora

import androidx.compose.ui.graphics.Color
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.network.NetworkCapabilitySnapshot
import app.kurozora.core.network.connectivityStatusFrom
import app.kurozora.ui.components.AppStatusBarItem
import app.kurozora.ui.components.AppStatusBarKind
import app.kurozora.ui.components.OfflineStatusBarColor
import app.kurozora.ui.components.TopBannerState
import app.kurozora.ui.components.resolveStatusBarColors
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.ui.theme.shouldUseLightSystemBarIcons
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class PhaseP1StatusBarTest {

    @Test
    fun topBannerState_showOfflineDownloadingSyncingCustomAndDismiss_transitionsCleanly() {
        val state = TopBannerState()

        // Initial state
        assertNull(state.activeItem.value)
        assertNull(state.message.value)
        assertFalse(state.isVisible)

        // Offline
        state.showOffline()
        val offline = state.activeItem.value
        assertNotNull(offline)
        assertEquals(AppStatusBarKind.OFFLINE, offline!!.kind)
        assertEquals("You are offline — changes will sync automatically", offline.message)
        assertNull(offline.progress)
        assertTrue(state.isVisible)
        assertEquals(offline.message, state.message.value?.text)

        // Downloading with determinate progress & clamping
        state.showDownloading("Downloading Episode 12...", progress = 0.65f)
        val downloading = state.activeItem.value!!
        assertEquals(AppStatusBarKind.DOWNLOADING, downloading.kind)
        assertEquals("Downloading Episode 12...", downloading.message)
        assertEquals(0.65f, downloading.progress!!, 0.0001f)
        assertTrue(state.message.value?.showProgress == true)

        state.showDownloading("Finishing download...", progress = 1.8f)
        assertEquals(1.0f, state.activeItem.value!!.progress!!, 0.0001f)

        state.showDownloading("Preparing download...", progress = null)
        assertNull(state.activeItem.value!!.progress)

        // Syncing
        state.showSyncing("Syncing 3 offline action(s)...")
        val syncing = state.activeItem.value!!
        assertEquals(AppStatusBarKind.SYNCING, syncing.kind)
        assertEquals("Syncing 3 offline action(s)...", syncing.message)
        assertTrue(state.message.value?.showProgress == true)

        // Custom item with custom colors and action callback
        var actionTriggered = false
        val customBg = Color(0xFF7C3AED)
        val customFg = Color(0xFFFEF08A)
        state.show(
            AppStatusBarItem(
                message = "New theme pack available",
                kind = AppStatusBarKind.INFO,
                customBackgroundColor = customBg,
                customContentColor = customFg,
                actionLabel = "View",
                onAction = { actionTriggered = true },
            )
        )
        val custom = state.activeItem.value!!
        assertEquals(AppStatusBarKind.INFO, custom.kind)
        assertEquals(customBg, custom.customBackgroundColor)
        assertEquals(customFg, custom.customContentColor)
        assertEquals("View", custom.actionLabel)
        custom.onAction?.invoke()
        assertTrue(actionTriggered)

        // Dismiss clears both activeItem and backward-compatible message
        state.dismiss()
        assertNull(state.activeItem.value)
        assertNull(state.message.value)
        assertFalse(state.isVisible)

        // Backward-compatible show(String) and hide()
        state.show("Legacy offline warning")
        assertEquals(AppStatusBarKind.OFFLINE, state.activeItem.value?.kind)
        assertEquals("Legacy offline warning", state.activeItem.value?.message)
        state.hide()
        assertNull(state.activeItem.value)
        assertFalse(state.isVisible)
    }

    @Test
    fun topBannerState_showTemporary_autoDismissesAfterDuration() = runTest {
        val state = TopBannerState(scope = this)

        state.showTemporary(
            item = AppStatusBarItem(message = "Back online", kind = AppStatusBarKind.SUCCESS),
            duration = 3.seconds,
        )
        assertEquals(AppStatusBarKind.SUCCESS, state.activeItem.value?.kind)
        assertEquals("Back online", state.activeItem.value?.message)

        advanceTimeBy(2_500L)
        runCurrent()
        assertNotNull("Banner must stay visible before duration elapses", state.activeItem.value)

        advanceTimeBy(600L)
        runCurrent()
        assertNull("Banner must auto-dismiss after duration elapses", state.activeItem.value)
        assertNull(state.message.value)
    }

    @Test
    fun topBannerState_showErrorSuccessInfo_autoDismissByDefaultAndRespectNullDuration() = runTest {
        val state = TopBannerState(scope = this)

        // Error auto-dismisses after default 4s
        state.showError("Something went wrong")
        assertEquals(AppStatusBarKind.ERROR, state.activeItem.value?.kind)
        advanceTimeBy(3_500L)
        runCurrent()
        assertNotNull("Error banner must stay visible before 4s elapses", state.activeItem.value)
        advanceTimeBy(600L)
        runCurrent()
        assertNull("Error banner must auto-dismiss after default 4s", state.activeItem.value)

        // Success auto-dismisses after default 3s
        state.showSuccess("Saved")
        assertEquals(AppStatusBarKind.SUCCESS, state.activeItem.value?.kind)
        advanceTimeBy(3_100L)
        runCurrent()
        assertNull("Success banner must auto-dismiss after default 3s", state.activeItem.value)

        // Info auto-dismisses after default 3s
        state.showInfo("Notice")
        assertEquals(AppStatusBarKind.INFO, state.activeItem.value?.kind)
        advanceTimeBy(3_100L)
        runCurrent()
        assertNull("Info banner must auto-dismiss after default 3s", state.activeItem.value)

        // Explicit duration = null stays persistent
        state.showError("Persistent error", duration = null)
        advanceTimeBy(10_000L)
        runCurrent()
        assertNotNull("Explicit duration=null error banner must remain visible", state.activeItem.value)
        state.dismiss()
        assertNull(state.activeItem.value)
    }

    @Test
    fun resolveStatusBarColors_mapsEveryKindAndFallsBackToThemePrimaryWhenDismissed() {
        val darkTheme = KurozoraThemes.KurozoraDefault
        val lightTheme = KurozoraThemes.DayLight

        // Dismissed (null) -> theme bgPrimary & textPrimary
        assertEquals(
            darkTheme.bgPrimary to darkTheme.textPrimary,
            resolveStatusBarColors(item = null, defaultThemeColors = darkTheme),
        )
        assertEquals(
            lightTheme.bgPrimary to lightTheme.textPrimary,
            resolveStatusBarColors(item = null, defaultThemeColors = lightTheme),
        )

        // OFFLINE -> theme tint (full Kurozora primary orange on default theme) + accessible btnTintedText
        assertEquals(
            darkTheme.tint to darkTheme.btnTintedText,
            resolveStatusBarColors(
                item = AppStatusBarItem("Offline", AppStatusBarKind.OFFLINE),
                defaultThemeColors = darkTheme,
            ),
        )
        assertEquals(Color(0xFFFF9300), OfflineStatusBarColor)
        assertEquals(OfflineStatusBarColor, darkTheme.tint)
        assertEquals(
            KurozoraThemes.Grass.tint to KurozoraThemes.Grass.btnTintedText,
            resolveStatusBarColors(
                item = AppStatusBarItem("Offline", AppStatusBarKind.OFFLINE),
                defaultThemeColors = KurozoraThemes.Grass,
            ),
        )

        // ERROR -> dangerRed + white text
        assertEquals(
            darkTheme.dangerRed to Color.White,
            resolveStatusBarColors(
                item = AppStatusBarItem("Failed", AppStatusBarKind.ERROR),
                defaultThemeColors = darkTheme,
            ),
        )

        // SUCCESS -> successGreen + white text
        assertEquals(
            darkTheme.successGreen to Color.White,
            resolveStatusBarColors(
                item = AppStatusBarItem("Synced", AppStatusBarKind.SUCCESS),
                defaultThemeColors = darkTheme,
            ),
        )

        // DOWNLOADING / SYNCING / INFO -> theme tint + accessible btnTintedText
        listOf(
            AppStatusBarKind.DOWNLOADING,
            AppStatusBarKind.SYNCING,
            AppStatusBarKind.INFO,
        ).forEach { kind ->
            assertEquals(
                KurozoraThemes.Sky.tint to KurozoraThemes.Sky.btnTintedText,
                resolveStatusBarColors(
                    item = AppStatusBarItem("Working...", kind),
                    defaultThemeColors = KurozoraThemes.Sky,
                ),
            )
        }

        // Custom color overrides take precedence
        val customBg = Color(0xFF0F172A)
        val customFg = Color(0xFF38BDF8)
        assertEquals(
            customBg to customFg,
            resolveStatusBarColors(
                item = AppStatusBarItem(
                    message = "Custom",
                    kind = AppStatusBarKind.OFFLINE,
                    customBackgroundColor = customBg,
                    customContentColor = customFg,
                ),
                defaultThemeColors = darkTheme,
            ),
        )
    }

    @Test
    fun shouldUseLightSystemBarIcons_adaptsToDarkLightThemesAndActiveStatusBanner() {
        assertFalse(shouldUseLightSystemBarIcons(KurozoraThemes.KurozoraDefault.bgPrimary))
        assertFalse(shouldUseLightSystemBarIcons(KurozoraThemes.NightDark.bgPrimary))
        assertFalse(shouldUseLightSystemBarIcons(KurozoraThemes.BlackOLED.bgPrimary))
        assertFalse(shouldUseLightSystemBarIcons(KurozoraThemes.Grass.bgPrimary))
        assertFalse(shouldUseLightSystemBarIcons(KurozoraThemes.Sky.bgPrimary))
        assertFalse(shouldUseLightSystemBarIcons(KurozoraThemes.Sakura.bgPrimary))
        assertFalse(shouldUseLightSystemBarIcons(OfflineStatusBarColor))
        assertTrue(shouldUseLightSystemBarIcons(KurozoraThemes.DayLight.bgPrimary))
    }

    @Test
    fun connectivityStatusFrom_requiresBothInternetAndValidatedActiveNetwork() {
        assertEquals(
            ConnectivityStatus.Online,
            connectivityStatusFrom(
                NetworkCapabilitySnapshot(hasInternet = true, isValidated = true, isMetered = false)
            ),
        )
        assertEquals(
            ConnectivityStatus.Offline,
            connectivityStatusFrom(
                NetworkCapabilitySnapshot(hasInternet = true, isValidated = false, isMetered = false)
            ),
        )
        assertEquals(
            ConnectivityStatus.Offline,
            connectivityStatusFrom(null),
        )
    }
}
