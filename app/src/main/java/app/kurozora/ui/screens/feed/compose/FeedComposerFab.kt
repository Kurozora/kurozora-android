package app.kurozora.ui.screens.feed.compose

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors

/** How far a list has to move, in pixels, before the button changes shape. */
private const val SCROLL_THRESHOLD_PX = 12f

/**
 * Tracks the list's scroll direction: the button shrinks to its icon while reading down and
 * shows its label again on the way back up. Attach [connection] with `Modifier.nestedScroll`.
 */
@Stable
class FeedComposerFabState {
    var expanded by mutableStateOf(true)
        private set

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            when {
                available.y < -SCROLL_THRESHOLD_PX -> expanded = false
                available.y > SCROLL_THRESHOLD_PX -> expanded = true
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberFeedComposerFabState(): FeedComposerFabState = remember { FeedComposerFabState() }

/** The feed's floating action button: opens the composer when signed in, or Sign in for guests. */
@Composable
fun FeedComposerFab(
    state: FeedComposerFabState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isGuest: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val label = stringResource(if (isGuest) R.string.nav_sign_in else R.string.action_post)
    val description = stringResource(if (isGuest) R.string.nav_sign_in else R.string.feed_composer_new_post)
    ExtendedFloatingActionButton(
        text = { Text(label, fontWeight = FontWeight.Bold) },
        icon = {
            Icon(
                imageVector = if (isGuest) Icons.AutoMirrored.Filled.Login else Icons.Filled.Edit,
                contentDescription = null,
            )
        },
        expanded = state.expanded,
        onClick = onClick,
        containerColor = colors.tint,
        contentColor = colors.btnTintedText,
        modifier = modifier.semantics { contentDescription = description },
    )
}
