package app.kurozora.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch

/**
 * `WriteReviewModal` (`show-review-box`) supporting creating and editing reviews with
 * half-star rating (`0.5`..`5.0`), review body, recommendation selector, spoiler toggle,
 * private notes, and real API error surfacing (never faking success on error).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WriteReviewModal(
    targetTitle: String,
    initialScore: Double = 4.5,
    initialReviewText: String = "",
    initialRecommendation: String = "Recommended",
    initialIsSpoiler: Boolean = false,
    initialPrivateNotes: String = "",
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: suspend (score: Double, reviewText: String, recommendation: String, isSpoiler: Boolean, privateNotes: String) -> String?,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val haptics = rememberKurozoraHaptics()
    val scope = rememberCoroutineScope()
    var selectedScore by remember { mutableDoubleStateOf(initialScore.coerceIn(0.5, 5.0)) }
    var reviewText by remember { mutableStateOf(initialReviewText) }
    var recommendation by remember { mutableStateOf(initialRecommendation) }
    var isSpoiler by remember { mutableStateOf(initialIsSpoiler) }
    var privateNotes by remember { mutableStateOf(initialPrivateNotes) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    text = if (isEditing) stringResource(R.string.ratings_edit_review) else stringResource(R.string.ratings_write_review),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            HorizontalDivider(color = colors.borderPrimary)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = colors.dangerRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Click to Rate inline row (0.5..5.0)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(stringResource(R.string.review_click_to_rate), color = colors.textPrimary, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (star in 1..5) {
                            val icon = when {
                                selectedScore >= star -> Icons.Default.Star
                                selectedScore >= star - 0.5 -> Icons.AutoMirrored.Filled.StarHalf
                                else -> Icons.Default.StarBorder
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = "$star / 5 — $targetTitle",
                                tint = colors.tint,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clickable(enabled = !isSubmitting) {
                                        haptics.tap()
                                        selectedScore = if (selectedScore == star.toDouble()) {
                                            (star - 0.5).coerceAtLeast(0.5)
                                        } else {
                                            star.toDouble()
                                        }
                                    }
                            )
                        }
                    }
                    Text(
                        text = isolateLtr(String.format(locale, "%.1f / 5.0", selectedScore)),
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Review Textarea
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.review_label), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .padding(12.dp)
                    ) {
                        if (reviewText.isEmpty()) {
                            Text(stringResource(R.string.feed_compose_placeholder), color = colors.textSecondary, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = reviewText,
                            onValueChange = { if (!isSubmitting) reviewText = it },
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(colors.tint),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Horizontal inline Recommendation radio group (preserves canonical English keys for SDK)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.review_recommendation), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Recommended" to stringResource(R.string.review_rec_recommended),
                            "Mixed Feelings" to stringResource(R.string.review_rec_mixed),
                            "Not Recommended" to stringResource(R.string.review_rec_not_recommended),
                        ).forEach { (canonicalKey, displayLabel) ->
                            val selected = recommendation == canonicalKey
                            Row(
                                modifier = Modifier.clickable(enabled = !isSubmitting) { recommendation = canonicalKey },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .border(if (selected) 4.dp else 1.dp, if (selected) colors.tint else colors.borderPrimary, CircleShape)
                                )
                                Text(displayLabel, color = colors.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Spoiler Checkbox
                Row(
                    modifier = Modifier.clickable(enabled = !isSubmitting) { isSpoiler = !isSpoiler },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (isSpoiler) colors.tint else Color.White)
                            .border(1.dp, if (isSpoiler) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSpoiler) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = colors.btnTintedText, modifier = Modifier.size(12.dp))
                        }
                    }
                    Text(stringResource(R.string.feed_spoiler), color = colors.textPrimary, fontSize = 13.sp)
                }

                HorizontalDivider(color = colors.borderPrimary)

                // Private Notes Textarea
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.review_private_notes), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .padding(12.dp)
                    ) {
                        if (privateNotes.isEmpty()) {
                            Text(stringResource(R.string.review_private_notes_placeholder), color = colors.textSecondary, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = privateNotes,
                            onValueChange = { if (!isSubmitting) privateNotes = it },
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(colors.tint),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Footer Bar (`bgSecondary`): outlined orange CANCEL + filled orange SUBMIT
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                        .clickable(enabled = !isSubmitting) { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.action_cancel).uppercase(), color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (isSubmitting) colors.tint.copy(alpha = 0.55f) else colors.tint)
                        .clickable(enabled = !isSubmitting) {
                            haptics.confirm()
                            isSubmitting = true
                            errorMessage = null
                            scope.launch {
                                val err = onSubmit(selectedScore, reviewText, recommendation, isSpoiler, privateNotes)
                                isSubmitting = false
                                if (err == null) {
                                    onDismiss()
                                } else {
                                    haptics.reject()
                                    errorMessage = err
                                }
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isSubmitting) stringResource(R.string.action_submitting) else stringResource(R.string.action_submit).uppercase(),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
