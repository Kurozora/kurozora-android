package app.kurozora.ui.screens.feed.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Loading skeleton matching [app.kurozora.ui.components.cards.FeedMessageCard]'s vertical layout
 * so content doesn't jump when the first page resolves.
 */
@Composable
fun FeedSkeletonCard(
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    val pulse = rememberInfiniteTransition(label = "feed_skeleton_pulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "feed_skeleton_alpha",
    )
    val placeholder = colors.bgTertiary.copy(alpha = alpha)
    val pill = RoundedCornerShape(6.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(placeholder),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(14.dp)
                            .clip(pill)
                            .background(placeholder),
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(11.dp)
                            .clip(pill)
                            .background(placeholder),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.28f)
                        .height(11.dp)
                        .clip(pill)
                        .background(placeholder),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(13.dp)
                        .clip(pill)
                        .background(placeholder),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .height(13.dp)
                        .clip(pill)
                        .background(placeholder),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(16.dp)
                                .clip(pill)
                                .background(placeholder),
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(color = colors.borderPrimary)
        }
    }
}
