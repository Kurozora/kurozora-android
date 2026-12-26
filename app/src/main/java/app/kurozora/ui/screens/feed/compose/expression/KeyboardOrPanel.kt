package app.kurozora.ui.screens.feed.compose.expression

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.kurozora.core.feed.gifs.GifPicker
import app.kurozora.ui.screens.feed.compose.ExpressionTab
import kotlinx.coroutines.delay

/** Used until the keyboard has been seen once. */
private val FallbackPanelHeight = 300.dp

/** Split-screen fallback minimum window height (px) before shrinking the panel compactly. */
private const val COMPACT_WINDOW_THRESHOLD_PX = 500

/** The panel's compact height while searching over a visible soft keyboard. */
private val MinSearchingPanelHeight = 160.dp
private val MaxSearchingPanelHeight = 260.dp

/** How long to hold the panel's space for a keyboard that may never come, as with a hardware one. */
private const val KEYBOARD_WAIT_MILLIS = 800L

/** Pure-JVM state rules for keyboard-to-panel transitions and height persistence. */
internal object KeyboardOrPanelLogic {
    /** Uses animation target only so a closing keyboard (`imeTarget == 0`) never reads as open. */
    fun isKeyboardUp(imeTargetPx: Int, navigationBarPx: Int): Boolean =
        imeTargetPx > navigationBarPx

    /** Persist only steady/opening keyboard targets, never mid-animation or search-mode frames. */
    fun shouldPersistKeyboardHeight(
        imeTargetPx: Int,
        navigationBarPx: Int,
        isSearching: Boolean,
    ): Boolean = isKeyboardUp(imeTargetPx, navigationBarPx) && !isSearching
}

/**
 * The space under the composer's bottom bar: the keyboard's, or the expression panel in its place.
 *
 * The panel opens at the persisted keyboard height, holds `max(panel, ime)` asymmetrically so
 * text above does not jump while transitioning, and shrinks dynamically on split-screen windows.
 * Closing the panel to return to the keyboard is driven explicitly by editor focus changes in
 * the caller, never by tab-search unmounting inside the panel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyboardOrPanel(
    tab: ExpressionTab?,
    recent: List<String>,
    actions: ExpressionPanelActions,
    gifs: GifPicker? = null,
    keyboardHeightPx: Int,
    onKeyboardHeight: (Int) -> Unit,
    awaitingKeyboard: Boolean,
    onKeyboardSettled: () -> Unit,
    isSearching: Boolean,
) {
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
    val ime = WindowInsets.ime.getBottom(density)
    val imeTarget = WindowInsets.imeAnimationTarget.getBottom(density)
    val navigationBar = WindowInsets.navigationBars.getBottom(density)
    val keyboardUp = KeyboardOrPanelLogic.isKeyboardUp(imeTarget, navigationBar)

    LaunchedEffect(imeTarget, isSearching) {
        if (KeyboardOrPanelLogic.shouldPersistKeyboardHeight(imeTarget, navigationBar, isSearching)) {
            onKeyboardHeight(imeTarget)
        }
    }
    LaunchedEffect(awaitingKeyboard, keyboardUp, ime, imeTarget) {
        if (awaitingKeyboard && keyboardUp && ime >= imeTarget) onKeyboardSettled()
    }
    LaunchedEffect(awaitingKeyboard) {
        if (awaitingKeyboard) {
            delay(KEYBOARD_WAIT_MILLIS)
            onKeyboardSettled()
        }
    }

    val panelPx = keyboardHeightPx.takeIf { it > navigationBar }
        ?: (with(density) { FallbackPanelHeight.roundToPx() } + navigationBar)
    val toDp: (Int) -> androidx.compose.ui.unit.Dp = { with(density) { it.toDp() } }
    val remainingAfterIme = (screenHeightPx - ime).coerceAtLeast(0)

    when {
        tab != null -> {
            val searchingOverKeyboard = isSearching && keyboardUp
            val below = if (searchingOverKeyboard) ime else navigationBar
            val panelHeight = if (searchingOverKeyboard || remainingAfterIme < COMPACT_WINDOW_THRESHOLD_PX) {
                val availableDp = toDp((remainingAfterIme - with(density) { 180.dp.roundToPx() }).coerceAtLeast(0))
                availableDp.coerceIn(MinSearchingPanelHeight, MaxSearchingPanelHeight)
            } else {
                toDp((maxOf(panelPx, ime) - navigationBar).coerceAtLeast(0))
            }
            Column(Modifier.fillMaxWidth()) {
                ExpressionPanel(
                    tab = tab,
                    recent = recent,
                    actions = actions,
                    gifs = gifs,
                    modifier = Modifier.fillMaxWidth().height(panelHeight),
                )
                Spacer(Modifier.height(toDp(below)))
            }
        }
        awaitingKeyboard -> Spacer(Modifier.height(toDp(maxOf(panelPx, ime))))
        else -> Spacer(Modifier.height(toDp(maxOf(ime, navigationBar))))
    }
}
