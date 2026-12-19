package app.kurozora.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.RatingStyleSupport
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.EmojiScore
import kurozorakit.data.models.review.RatingCategory

/** The localized description of a Quick Reaction, matching `EmojiScore::getLocalizedDescription`. */
@Composable
fun emojiScoreLabel(score: EmojiScore): String = stringResource(
    when (score) {
        EmojiScore.disliked -> R.string.rating_reaction_disliked
        EmojiScore.neutral -> R.string.rating_reaction_neutral
        EmojiScore.liked -> R.string.rating_reaction_liked
    }
)

/**
 * The three Quick Reaction buttons (🙁 😐 😄) of the `Quick Reaction` rating style. The selected
 * reaction is highlighted; the others are dimmed once one is picked (`quick-reaction-rating.blade.php`).
 */
@Composable
fun QuickReactionRow(
    selected: EmojiScore?,
    onSelect: (EmojiScore) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    buttonSize: Dp = 40.dp,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiScore.ordered.forEach { score ->
            val isSelected = score == selected
            val label = emojiScoreLabel(score)
            Box(
                modifier = Modifier
                    .size(buttonSize)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.tint.copy(alpha = 0.22f) else colors.bgTertiary.copy(alpha = 0f))
                    .alpha(if (selected != null && !isSelected) 0.5f else 1f)
                    .semantics {
                        contentDescription = label
                        this.selected = isSelected
                    }
                    .clickable(enabled = enabled, role = Role.RadioButton) {
                        haptics.tap()
                        onSelect(score)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = score.emoji, fontSize = (buttonSize.value * 0.6f).sp)
            }
        }
    }
}

/** Confirms removing a rating that has a written review, which deletes the review as well. */
@Composable
fun RemoveRatingConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSecondary,
        title = {
            Text(stringResource(R.string.rating_remove_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(stringResource(R.string.rating_remove_message), color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_remove), color = colors.dangerRed, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/** The localized name of a rating category, falling back to the name the API returns. */
@Composable
fun ratingCategoryName(category: RatingCategory): String {
    val res = when (category.attributes.slug) {
        "story" -> R.string.rating_category_story
        "characters" -> R.string.rating_category_characters
        "world_building" -> R.string.rating_category_world
        "pacing" -> R.string.rating_category_pacing
        "direction" -> R.string.rating_category_direction
        "emotional_impact" -> R.string.rating_category_emotional
        "visuals" -> R.string.rating_category_visuals
        "sound" -> R.string.rating_category_sound
        "enjoyment" -> R.string.rating_category_enjoyment
        "gameplay" -> R.string.rating_category_gameplay
        "replayability" -> R.string.rating_category_replayability
        else -> null
    }
    return res?.let { stringResource(it) } ?: category.attributes.name
}

/**
 * One category of a detailed review: its name and description, a 0–10 slider in 0.5 steps, and an
 * optional note (`review-box.blade.php` detailed form / iOS `RatingCategoryCollectionViewCell`).
 */
@Composable
fun RatingCategoryScoreRow(
    category: RatingCategory,
    score: Double,
    note: String,
    onScoreChange: (Double) -> Unit,
    onNoteChange: (String) -> Unit,
    enabled: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val name = ratingCategoryName(category)
    var isNoteOpen by remember(category.id) { mutableStateOf(note.isNotBlank()) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = isolateLtr(String.format(locale, "%.1f", score)),
                color = colors.tint,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        category.attributes.description?.takeIf { it.isNotBlank() }?.let { description ->
            Text(description, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }
        // Keep the 0 → 10 scale left-to-right under RTL locales, like the other sliders in the app.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Slider(
                value = score.toFloat(),
                onValueChange = { onScoreChange(RatingStyleSupport.roundToHalf(it.toDouble())) },
                valueRange = RatingCategory.MIN_SCORE.toFloat()..RatingCategory.MAX_SCORE.toFloat(),
                steps = ((RatingCategory.MAX_SCORE - RatingCategory.MIN_SCORE) * 2).toInt() - 1,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = colors.tint,
                    activeTrackColor = colors.tint,
                    inactiveTrackColor = colors.borderPrimary,
                    activeTickColor = colors.tint.copy(alpha = 0f),
                    inactiveTickColor = colors.borderPrimary.copy(alpha = 0f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = name },
            )
        }
        if (isNoteOpen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                    .padding(10.dp),
            ) {
                if (note.isEmpty()) {
                    Text(
                        stringResource(R.string.review_category_note_placeholder, name),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                }
                BasicTextField(
                    value = note,
                    onValueChange = { if (enabled) onNoteChange(it) },
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(colors.tint),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Text(
                text = stringResource(R.string.review_category_add_note),
                color = colors.tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .clickable(enabled = enabled) { isNoteOpen = true }
                    .padding(vertical = 2.dp),
            )
        }
    }
}
