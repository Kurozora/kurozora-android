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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.kurozora.core.feed.gifs.GifPicker
import app.kurozora.ui.screens.feed.compose.ExpressionTab
import kotlinx.coroutines.delay

/** Used until the keyboard has been seen once. */
private val FallbackPanelHeight = 300.dp

/** The panel's height while its search field has the keyboard below it. */
private val SearchingPanelHeight = 240.dp

/** How long to hold the panel's space for a keyboard that may never come, as with a hardware one. */
private const val KEYBOARD_WAIT_MILLIS = 800L

/**
 * The space under the composer's bottom bar: the keyboard's, or the expression panel in its place.
 *
 * The panel opens at the last keyboard height, and while one replaces the other this keeps the
 * larger of the two, so the text above does not jump as the keyboard slides.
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
    onKeyboardOverPanel: () -> Unit,
) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val imeTarget = WindowInsets.imeAnimationTarget.getBottom(density)
    val navigationBar = WindowInsets.navigationBars.getBottom(density)
    val keyboardUp = imeTarget > navigationBar

    LaunchedEffect(imeTarget) {
        if (keyboardUp && !isSearching) onKeyboardHeight(imeTarget)
    }
    // Tapping the text while the panel is open brings the keyboard back in its place; so does
    // leaving the panel's search field for the text while the keyboard stays up.
    LaunchedEffect(keyboardUp, isSearching) {
        if (keyboardUp && tab != null && !isSearching) onKeyboardOverPanel()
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

    when {
        // One call site for the panel, so its search field keeps focus as the keyboard comes up.
        tab != null -> {
            val searchingOverKeyboard = isSearching && keyboardUp
            val below = if (searchingOverKeyboard) ime else navigationBar
            val panelHeight = if (searchingOverKeyboard) {
                SearchingPanelHeight
            } else {
                toDp(maxOf(panelPx, ime) - navigationBar)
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
