package app.kurozora.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

/**
 * A poll in a post, as X draws one.
 *
 * With [votes] null nobody has seen the results yet: the options are buttons, and [onVote] picks
 * one (null, as in the composer's preview, shows them without acting on taps). With [votes] the
 * results show as bars, the [chosen] option marked and the leader in bold.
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
    val shape = RoundedCornerShape(8.dp)
    val total = votes?.sum() ?: 0
    val leader = votes?.takeIf { total > 0 }?.let { counts -> counts.indexOf(counts.max()) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, option ->
            if (votes == null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(shape)
                        .border(1.dp, colors.tint, shape)
                        .selectable(
                            selected = false,
                            enabled = onVote != null,
                            role = Role.RadioButton,
                            onClick = { onVote?.invoke(index) },
                        ),
                ) {
                    Text(option, color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                val count = votes.getOrElse(index) { 0 }
                val share = if (total == 0) 0f else count.toFloat() / total
                val isLeader = index == leader
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(shape),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(share.coerceAtLeast(0.01f))
                            .background(if (isLeader) colors.tint.copy(alpha = 0.35f) else colors.bgTertiary),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .padding(horizontal = 12.dp),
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
                            text = "${(share * 100).toInt()}%",
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (isLeader) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
        Text(
            text = pluralStringResource(R.plurals.feed_poll_votes, total, total) + " · " + timeLeft,
            color = colors.textSecondary,
            fontSize = 13.sp,
        )
    }
}
