package app.kurozora.ui.components.messages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlin.math.roundToInt

/** Pure-JVM poll math helpers shared by UI and unit tests. */
internal object FeedPollMath {
    fun percentages(votes: List<Int>): List<Int> {
        val safe = votes.map { it.coerceAtLeast(0) }
        val total = safe.sum()
        if (total <= 0) return safe.map { 0 }
        return safe.map { count -> ((count.toFloat() / total) * 100f).roundToInt() }
    }

    /** Returns every index tied for the highest vote count; empty when no votes exist. */
    fun leaderIndices(votes: List<Int>): Set<Int> {
        val safe = votes.map { it.coerceAtLeast(0) }
        val max = safe.maxOrNull() ?: return emptySet()
        if (max <= 0) return emptySet()
        return safe.mapIndexedNotNull { idx, value -> if (value == max) idx else null }.toSet()
    }
}

/**
 * A poll in a post with `AnimatedContent` transition between voting buttons and result bars.
 *
 * With [votes] null nobody has seen the results yet: the options are `48.dp` radio buttons, and
 * [onVote] picks one (null, as in the composer's preview, shows them without acting on taps).
 * With [votes] the results show as proportional bars (`0f` width at 0%), tie-aware leaders in
 * bold, rounded percentages, and the [chosen] option marked.
 */
@Composable
fun FeedPollCard(
    options: List<String>,
    timeLeft: String,
    modifier: Modifier = Modifier,
    votes: List<Int>? = null,
    chosen: Int? = null,
    onVote: ((Int) -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(10.dp)
    val total = votes?.sumOf { it.coerceAtLeast(0) } ?: 0

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedContent(
            targetState = votes != null,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "feed_poll_mode",
        ) { showResults ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!showResults) {
                    options.forEachIndexed { index, option ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(shape)
                                .border(1.dp, colors.tint, shape)
                                .selectable(
                                    selected = false,
                                    enabled = onVote != null,
                                    role = Role.RadioButton,
                                    onClick = { onVote?.invoke(index) },
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = option,
                                color = colors.tint,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    val counts = votes.orEmpty()
                    val percents = FeedPollMath.percentages(counts)
                    val leaders = FeedPollMath.leaderIndices(counts)
                    options.forEachIndexed { index, option ->
                        val count = counts.getOrElse(index) { 0 }.coerceAtLeast(0)
                        val share = if (total == 0) 0f else count.toFloat() / total
                        val pct = percents.getOrElse(index) { 0 }
                        val isLeader = index in leaders
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(shape)
                                .background(colors.bgSecondary.copy(alpha = 0.55f)),
                        ) {
                            if (share > 0f) {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .fillMaxHeight(),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(share.coerceIn(0f, 1f))
                                            .background(if (isLeader) colors.tint.copy(alpha = 0.30f) else colors.bgTertiary),
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = if (index == chosen) "$option ✓" else option,
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = if (isLeader) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "$pct%",
                                    color = if (isLeader) colors.textPrimary else colors.textSecondary,
                                    fontSize = 15.sp,
                                    fontWeight = if (isLeader) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        }
        val metaText = if (timeLeft.isNotBlank()) {
            pluralStringResource(R.plurals.feed_poll_votes, total, total) + " · " + timeLeft
        } else {
            pluralStringResource(R.plurals.feed_poll_votes, total, total)
        }
        Text(
            text = metaText,
            color = colors.textSecondary,
            fontSize = 13.sp,
        )
    }
}
