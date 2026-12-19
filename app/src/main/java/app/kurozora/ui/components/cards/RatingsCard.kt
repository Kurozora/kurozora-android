package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.components.QuickReactionRow
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraStarRating
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.EmojiScore
import kurozorakit.data.enums.RatingStyle
import java.util.Locale
import kotlin.math.exp

/**
 * `RatingsAndReviewsCard` matching the `Ratings & Reviews` summary block on `https://kurozora.app`
 * detail pages (`4.6 out of 5`, `91% Positive`, score-derived 5-star distribution bars,
 * `"Tap to Rate"` stars, and `"Write a Review"` trigger).
 *
 * Caller controls outer horizontal spacing via [modifier] (eliminating the legacy double-padding bug).
 */
@Composable
fun RatingsAndReviewsCard(
    score: Double,
    ratingsCount: String,
    positivePercent: Int,
    onWriteReviewClick: () -> Unit,
    modifier: Modifier = Modifier,
    userRating: Double? = null,
    hasUserReview: Boolean = false,
    ratingStyle: RatingStyle = RatingStyle.standard,
    onQuickReaction: ((EmojiScore) -> Unit)? = null,
    isQuickReactionEnabled: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    val hasRatings = remember(score, ratingsCount) {
        val trimmed = ratingsCount.trim()
        score > 0.0 && trimmed != "0" && !trimmed.startsWith("0 ")
    }
    val distribution = remember(score, hasRatings) {
        computeRatingDistribution(score = score, hasRatings = hasRatings)
    }
    val hasUserRating = userRating != null && userRating > 0.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = String.format(Locale.US, "%.1f", score.coerceAtLeast(0.0)),
                    color = colors.textPrimary,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(stringResource(R.string.ratings_out_of_5), color = colors.textSecondary, fontSize = 12.sp)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                distribution.forEach { (stars, fill) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.width(56.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            repeat(stars) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(10.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(KurozoraDimens.ShapeFull)
                                .background(colors.bgTertiary),
                        ) {
                            if (fill > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fill.coerceIn(0f, 1f))
                                        .height(6.dp)
                                        .clip(KurozoraDimens.ShapeFull)
                                        .background(colors.tint),
                                )
                            }
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.ratings_positive, positivePercent),
                    color = if (hasRatings) colors.successGreen else colors.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(ratingsCount, color = colors.textSecondary, fontSize = 11.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ratingStyle == RatingStyle.quickReaction && onQuickReaction != null) {
                // Quick Reaction: one tap rates with an emoji; tapping the selected one removes the rating.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(if (hasUserRating) R.string.ratings_your_rating else R.string.ratings_tap_to_rate),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (hasUserRating) FontWeight.Medium else FontWeight.Normal,
                    )
                    QuickReactionRow(
                        selected = EmojiScore.fromRating(userRating),
                        onSelect = onQuickReaction,
                        enabled = isQuickReactionEnabled,
                        buttonSize = 34.dp,
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .clickable { onWriteReviewClick() }
                        .padding(vertical = 2.dp),
                ) {
                    if (hasUserRating) {
                        Text(
                            text = stringResource(R.string.ratings_your_rating),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        KurozoraStarRating(
                            score = userRating!!,
                            showNumeric = true,
                            starSize = 15.dp,
                        )
                    } else {
                        Text(stringResource(R.string.ratings_tap_to_rate), color = colors.textSecondary, fontSize = 12.sp)
                        KurozoraStarRating(
                            score = 0.0,
                            showNumeric = false,
                            starSize = 15.dp,
                            inactiveColor = colors.tint,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .background(if (hasUserRating) colors.tint.copy(alpha = 0.18f) else colors.bgTertiary)
                    .then(
                        if (hasUserRating) {
                            Modifier.border(1.dp, colors.tint.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onWriteReviewClick() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = when {
                        hasUserRating && hasUserReview -> stringResource(R.string.ratings_edit_review)
                        hasUserRating -> stringResource(R.string.ratings_edit_rating)
                        else -> stringResource(R.string.ratings_write_review)
                    },
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Computes a realistic normalized 5→1 star rating bar distribution centered around [score].
 * Returns all `0f` bars when [hasRatings] is false or [score] <= 0.0.
 */
internal fun computeRatingDistribution(
    score: Double,
    hasRatings: Boolean,
): List<Pair<Int, Float>> {
    if (!hasRatings || score <= 0.0) {
        return listOf(5 to 0f, 4 to 0f, 3 to 0f, 2 to 0f, 1 to 0f)
    }
    val clamped = score.coerceIn(1.0, 5.0)
    // Smooth Gaussian curve around the average score so 4.6 vs 3.1 vs 1.8 visually reflect reality
    val sigma = 0.85
    val rawWeights = (5 downTo 1).map { star ->
        val diff = star.toDouble() - clamped
        val weight = exp(-(diff * diff) / (2.0 * sigma * sigma))
        star to weight
    }
    val total = rawWeights.sumOf { it.second }.coerceAtLeast(1e-6)
    return rawWeights.map { (star, weight) ->
        star to (weight / total).toFloat().coerceIn(0f, 1f)
    }
}
