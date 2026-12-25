/*
 * Adapted from heron's TextCircularProgress (feature/compose/.../ComposePostBottomBar.kt),
 * Copyright 2024 Adetunji Dahunsi, licensed under the Apache License, Version 2.0:
 * http://www.apache.org/licenses/LICENSE-2.0
 * Changes: Kurozora colors, remaining count next to the ring, TalkBack description.
 */

package app.kurozora.ui.screens.feed.compose

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlin.math.abs
import kotlin.math.min

/** How many characters are left before the remaining count shows next to the ring, as on X. */
private const val SHOW_REMAINING_BELOW = 20

/**
 * A ring that fills as the message grows and turns red toward the limit, with the remaining
 * count once it gets close.
 */
@Composable
fun FeedComposerCounter(
    count: Int,
    limit: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val unbounded = count / limit.toFloat()
    val progress = min(1f, unbounded)
    val easing = remember { CubicBezierEasing(.42f, 0f, 1f, 0.58f) }
    val remaining = limit - count
    val description = if (remaining >= 0) {
        pluralStringResource(R.plurals.feed_composer_characters_left, remaining, remaining)
    } else {
        pluralStringResource(R.plurals.feed_composer_characters_over, abs(remaining), abs(remaining))
    }

    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (remaining <= SHOW_REMAINING_BELOW) {
            Text(
                text = remaining.toString(),
                color = if (remaining < 0) colors.dangerRed else colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.requiredSize(24.dp),
            strokeWidth = lerp(2.dp, 4.dp, ((unbounded - 1f) * 4f).coerceIn(0f, 1f)),
            color = lerp(colors.tint, colors.dangerRed, easing.transform(progress)),
            trackColor = colors.secondarySeparator,
        )
    }
}
