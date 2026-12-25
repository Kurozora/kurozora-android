package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.components.messages.FeedMarkdownBody
import app.kurozora.ui.theme.LocalKurozoraColors

/** The post as the feed will show it, drawn by the same [FeedMarkdownBody] the feed uses. */
@Composable
internal fun FeedMarkdownPreview(text: String, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    var revealSpoilers by rememberSaveable { mutableStateOf(false) }

    if (text.isBlank()) {
        Text(
            text = stringResource(R.string.feed_composer_preview_empty),
            color = colors.textSecondary,
            fontSize = 15.sp,
            modifier = modifier.padding(top = 8.dp),
        )
        return
    }

    FeedMarkdownBody(
        text = text,
        revealSpoilers = revealSpoilers,
        onToggleSpoilers = { revealSpoilers = !revealSpoilers },
        modifier = modifier.padding(top = 8.dp),
    )
}
