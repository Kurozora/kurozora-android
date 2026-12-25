package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.poll.PollDraft
import app.kurozora.ui.R
import app.kurozora.ui.components.messages.FeedMarkdownBody
import app.kurozora.ui.components.messages.FeedMediaGrid
import app.kurozora.ui.components.messages.FeedMediaItem
import app.kurozora.ui.components.messages.FeedPollCard
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * The post as the feed will show it: the text drawn by the same [FeedMarkdownBody] the feed
 * uses, then its pictures and its poll, as nobody has voted yet.
 */
@Composable
internal fun FeedMarkdownPreview(
    text: String,
    modifier: Modifier = Modifier,
    media: List<ComposerMedia> = emptyList(),
    poll: PollDraft? = null,
) {
    val colors = LocalKurozoraColors.current
    val pollOptions = poll?.cleanOptions.orEmpty()

    Column(modifier = modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (text.isNotBlank()) {
            FeedMarkdownBody(text = text)
        } else if (media.isEmpty() && pollOptions.isEmpty()) {
            Text(
                text = stringResource(R.string.feed_composer_preview_empty),
                color = colors.textSecondary,
                fontSize = 15.sp,
            )
        }
        if (media.isNotEmpty()) {
            FeedMediaGrid(items = media.map { FeedMediaItem(it.uri, it.altText) })
        }
        if (poll != null && pollOptions.isNotEmpty()) {
            FeedPollCard(
                options = pollOptions,
                timeLeft = stringResource(R.string.feed_poll_time_left, stringResource(pollDurationLabel(poll.durationMinutes))),
            )
        }
    }
}
