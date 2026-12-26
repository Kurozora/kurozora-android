package app.kurozora.ui.screens.feed.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Draws clean vertical (`Linear`) or curved Bezier (`Tree`) thread connector lines behind a reply
 * or ancestor row, aligned with avatar centers (heron-style connector pattern).
 */
fun Modifier.threadConnectorLines(
    depth: Int,
    hasLineAbove: Boolean,
    hasLineBelow: Boolean,
    isTreeMode: Boolean,
    lineColor: Color,
    indentPerLevel: Dp = 20.dp,
    strokeWidth: Dp = 2.dp,
): Modifier = drawBehind {
    if (depth <= 0 && !hasLineAbove && !hasLineBelow) return@drawBehind
    val strokePx = strokeWidth.toPx()
    val isRtl = layoutDirection == LayoutDirection.Rtl
    fun resolveX(startOffsetPx: Float): Float = if (isRtl) size.width - startOffsetPx else startOffsetPx

    val gutterOffset = if (depth > 0) {
        (indentPerLevel * (depth - 1)).toPx() + indentPerLevel.toPx() * 0.55f
    } else {
        // Stay cleanly inside the card's 16.dp start margin so the rail never crosses body text.
        8.dp.toPx()
    }
    val gutterX = resolveX(gutterOffset)
    val joinY = 33.dp.toPx()

    if (depth == 0) {
        val startY = if (hasLineAbove) 0f else joinY
        val endY = if (hasLineBelow) size.height else joinY
        if (endY > startY) {
            drawLine(
                color = lineColor,
                start = Offset(gutterX, startY),
                end = Offset(gutterX, endY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
        return@drawBehind
    }

    if (isTreeMode) {
        val branchTargetX = resolveX(gutterOffset + 12.dp.toPx())
        val path = Path().apply {
            moveTo(gutterX, 0f)
            lineTo(gutterX, (joinY - 12.dp.toPx()).coerceAtLeast(0f))
            quadraticTo(
                gutterX, joinY,
                branchTargetX, joinY,
            )
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        if (hasLineBelow) {
            drawLine(
                color = lineColor,
                start = Offset(gutterX, joinY - 12.dp.toPx()),
                end = Offset(gutterX, size.height),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    } else {
        drawLine(
            color = lineColor,
            start = Offset(gutterX, 0f),
            end = Offset(gutterX, if (hasLineBelow) size.height else joinY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Clickable stats strip shown below the focal post on `/feed/{id}` (`Quotes`, `Re-shares`, `Likes`),
 * navigating to `/feed/{id}/activity`.
 */
@Composable
fun ThreadNoteStatsRow(
    quoteCount: Int?,
    reShareCount: Int,
    heartCount: Int,
    onOpenQuotes: () -> Unit,
    onOpenReShares: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    HorizontalDivider(color = colors.borderPrimary)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (quoteCount != null) {
            StatChip(
                count = quoteCount,
                label = stringResource(R.string.feed_thread_stats_quotes),
                onClick = onOpenQuotes,
            )
        }
        StatChip(
            count = reShareCount,
            label = stringResource(R.string.feed_thread_stats_reshares),
            onClick = onOpenReShares,
        )
        StatChip(
            count = heartCount,
            label = stringResource(R.string.feed_thread_stats_likes),
            onClick = onOpenReShares,
        )
    }
    HorizontalDivider(color = colors.borderPrimary)
}

@Composable
private fun StatChip(
    count: Int,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = count.coerceAtLeast(0).toString(),
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 13.sp,
        )
    }
}
