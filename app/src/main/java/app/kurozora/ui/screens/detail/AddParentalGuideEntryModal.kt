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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideDepiction
import kurozorakit.data.enums.ParentalGuideFrequency
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest

/**
 * Modal dialog allowing authenticated users to submit a new Parents Guide entry
 * with category, severity rating, frequency, depiction, description, and spoiler flag.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddParentalGuideEntryModal(
    targetTitle: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (ParentalGuideEntryRequest) -> String?,
) {
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    var selectedCategory by remember { mutableStateOf(ParentalGuideCategory.violenceAndGore) }
    var selectedRating by remember { mutableStateOf(ParentalGuideRating.mild) }
    var selectedFrequency by remember { mutableStateOf<ParentalGuideFrequency?>(ParentalGuideFrequency.occasional) }
    var selectedDepiction by remember { mutableStateOf<ParentalGuideDepiction?>(ParentalGuideDepiction.shown) }
    var reasonText by remember { mutableStateOf("") }
    var isSpoiler by remember { mutableStateOf(false) }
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(stringResource(R.string.pg_add_entry_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text(targetTitle, color = colors.textSecondary, fontSize = 12.sp)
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
                        Text(errorMessage.orEmpty(), color = colors.dangerRed, fontSize = 12.sp)
                    }
                }

                // Category
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.pg_category), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParentalGuideCategory.entries.forEach { cat ->
                            val selected = cat == selectedCategory
                            GuideChoiceChip(
                                label = cat.displayName,
                                selected = selected,
                                enabled = !isSubmitting,
                                onClick = { selectedCategory = cat }
                            )
                        }
                    }
                }

                // Severity / Rating
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.pg_severity), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParentalGuideRating.entries.forEach { rating ->
                            GuideChoiceChip(
                                label = rating.displayName,
                                selected = rating == selectedRating,
                                enabled = !isSubmitting,
                                onClick = { selectedRating = rating }
                            )
                        }
                    }
                }

                // Frequency
                if (selectedCategory.supportsFrequency) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.pg_frequency), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ParentalGuideFrequency.entries.forEach { freq ->
                                GuideChoiceChip(
                                    label = freq.displayName,
                                    selected = freq == selectedFrequency,
                                    enabled = !isSubmitting,
                                    onClick = { selectedFrequency = if (selectedFrequency == freq) null else freq }
                                )
                            }
                        }
                    }
                }

                // Depiction
                if (selectedCategory.supportsDepiction) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.pg_depiction), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ParentalGuideDepiction.entries.forEach { dep ->
                                GuideChoiceChip(
                                    label = dep.displayName,
                                    selected = dep == selectedDepiction,
                                    enabled = !isSubmitting,
                                    onClick = { selectedDepiction = if (selectedDepiction == dep) null else dep }
                                )
                            }
                        }
                    }
                }

                // Description / Reason
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.pg_description), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .padding(12.dp)
                    ) {
                        if (reasonText.isEmpty()) {
                            Text(stringResource(R.string.pg_description_placeholder), color = colors.textSecondary, fontSize = 13.sp)
                        }
                        BasicTextField(
                            value = reasonText,
                            onValueChange = { if (!isSubmitting) reasonText = it },
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(colors.tint),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Spoiler toggle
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
                    Text(stringResource(R.string.pg_contains_spoilers), color = colors.textPrimary, fontSize = 13.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End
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
                            isSubmitting = true
                            errorMessage = null
                            val req = ParentalGuideEntryRequest(
                                category = selectedCategory.rawValue,
                                rating = selectedRating.rawValue,
                                frequency = selectedFrequency?.rawValue,
                                depiction = if (selectedCategory.supportsDepiction) selectedDepiction?.rawValue else null,
                                reason = reasonText.trim().ifBlank { null },
                                isSpoiler = isSpoiler,
                            )
                            scope.launch {
                                val err = onSubmit(req)
                                isSubmitting = false
                                if (err == null) {
                                    onDismiss()
                                } else {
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

@Composable
private fun GuideChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(if (selected) colors.tint else colors.bgSecondary)
            .border(1.dp, if (selected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.btnTintedText else colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
