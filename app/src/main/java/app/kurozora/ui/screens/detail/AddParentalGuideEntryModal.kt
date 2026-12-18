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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.ui.R
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideCategoryIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideDepictionIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideFrequencyIcon
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideSeverityColor
import app.kurozora.ui.screens.detail.parentalguide.parentalGuideSeverityIcon
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideDepiction
import kurozorakit.data.enums.ParentalGuideFrequency
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.models.parentalguide.ParentalGuideEntry
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest

private const val MAX_REASON_LENGTH = 1000

/**
 * Modal dialog allowing authenticated users to submit or edit a Parents Guide entry
 * with icon-backed category, color-coded severity rating, frequency, depiction,
 * objective description, and themed spoiler toggle.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddParentalGuideEntryModal(
    targetTitle: String,
    initialCategory: ParentalGuideCategory? = null,
    editingEntry: ParentalGuideEntry? = null,
    onDismiss: () -> Unit,
    onSubmit: suspend (ParentalGuideEntryRequest) -> String?,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val scope = rememberCoroutineScope()
    val isEditing = editingEntry != null

    var selectedCategory by remember(editingEntry?.id, initialCategory) {
        mutableStateOf(
            editingEntry?.attributes?.category
                ?: initialCategory
                ?: ParentalGuideCategory.violenceAndGore
        )
    }
    var selectedRating by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.attributes?.rating ?: ParentalGuideRating.mild)
    }
    var selectedFrequency by remember(editingEntry?.id) {
        mutableStateOf<ParentalGuideFrequency?>(
            if (isEditing) editingEntry?.attributes?.frequency else ParentalGuideFrequency.occasional
        )
    }
    var selectedDepiction by remember(editingEntry?.id) {
        mutableStateOf<ParentalGuideDepiction?>(
            if (isEditing) editingEntry?.attributes?.depiction else ParentalGuideDepiction.shown
        )
    }
    var reasonText by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.attributes?.reason.orEmpty())
    }
    var isSpoiler by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.attributes?.isSpoiler ?: false)
    }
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
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isEditing) R.string.pg_edit_entry_title else R.string.pg_add_entry_title
                        ),
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = targetTitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.bgSecondary)
                        .clickable(enabled = !isSubmitting) { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            HorizontalDivider(color = colors.borderPrimary)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.pg_category),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ParentalGuideCategory.entries.forEach { cat ->
                            val selected = cat == selectedCategory
                            GuideChoiceChip(
                                label = cat.displayName,
                                icon = parentalGuideCategoryIcon(cat),
                                selected = selected,
                                enabled = !isSubmitting,
                                onClick = {
                                    haptics.tap()
                                    selectedCategory = cat
                                }
                            )
                        }
                    }
                }

                // Severity / Rating (color-coded)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.pg_severity),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ParentalGuideRating.entries.forEach { rating ->
                            val sevColor = parentalGuideSeverityColor(rating, colors)
                            GuideChoiceChip(
                                label = rating.displayName,
                                icon = parentalGuideSeverityIcon(rating),
                                selected = rating == selectedRating,
                                enabled = !isSubmitting,
                                accentColor = sevColor,
                                onClick = {
                                    haptics.tap()
                                    selectedRating = rating
                                }
                            )
                        }
                    }
                }

                // Frequency
                if (selectedCategory.supportsFrequency) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.pg_frequency),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ParentalGuideFrequency.entries.forEach { freq ->
                                GuideChoiceChip(
                                    label = freq.displayName,
                                    icon = parentalGuideFrequencyIcon(freq),
                                    selected = freq == selectedFrequency,
                                    enabled = !isSubmitting,
                                    onClick = {
                                        haptics.tap()
                                        selectedFrequency = if (selectedFrequency == freq) null else freq
                                    }
                                )
                            }
                        }
                    }
                }

                // Depiction
                if (selectedCategory.supportsDepiction) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.pg_depiction),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ParentalGuideDepiction.entries.forEach { dep ->
                                GuideChoiceChip(
                                    label = dep.displayName,
                                    icon = parentalGuideDepictionIcon(dep),
                                    selected = dep == selectedDepiction,
                                    enabled = !isSubmitting,
                                    onClick = {
                                        haptics.tap()
                                        selectedDepiction = if (selectedDepiction == dep) null else dep
                                    }
                                )
                            }
                        }
                    }
                }

                // Description / Reason
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.pg_description),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${reasonText.length}/$MAX_REASON_LENGTH",
                            color = colors.textSecondary.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .padding(12.dp)
                    ) {
                        if (reasonText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.pg_description_placeholder),
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = reasonText,
                            onValueChange = { if (!isSubmitting && it.length <= MAX_REASON_LENGTH) reasonText = it },
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp, lineHeight = 19.sp),
                            cursorBrush = SolidColor(colors.tint),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Themed Spoiler Switch Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(
                            1.dp,
                            if (isSpoiler) colors.tint.copy(alpha = 0.5f) else colors.borderPrimary,
                            KurozoraDimens.ShapeLg
                        )
                        .clickable(enabled = !isSubmitting) {
                            haptics.tap()
                            isSpoiler = !isSpoiler
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = if (isSpoiler) colors.tint else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.pg_contains_spoilers),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = isSpoiler,
                        onCheckedChange = {
                            if (!isSubmitting) {
                                haptics.tap()
                                isSpoiler = it
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.btnTintedText,
                            checkedTrackColor = colors.tint,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.bgTertiary,
                            uncheckedBorderColor = colors.borderPrimary,
                        )
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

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
                        .clip(KurozoraDimens.ShapeFull)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                        .clickable(enabled = !isSubmitting) { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel).uppercase(),
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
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
                        .padding(horizontal = 20.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = if (isSubmitting) stringResource(R.string.action_submitting)
                        else stringResource(R.string.action_submit).uppercase(),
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
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    accentColor: Color? = null,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val resolvedAccent = accentColor ?: colors.tint
    val bgColor = when {
        selected && accentColor != null -> resolvedAccent.copy(alpha = 0.22f)
        selected -> colors.tint
        else -> colors.bgSecondary
    }
    val borderColor = if (selected) resolvedAccent else colors.borderPrimary
    val contentColor = when {
        selected && accentColor != null -> resolvedAccent
        selected -> colors.btnTintedText
        else -> colors.textPrimary
    }
    val iconColor = when {
        selected -> contentColor
        accentColor != null -> accentColor
        else -> colors.textSecondary
    }

    Row(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeFull)
            .background(bgColor)
            .border(if (selected) 1.3.dp else 1.dp, borderColor, KurozoraDimens.ShapeFull)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
