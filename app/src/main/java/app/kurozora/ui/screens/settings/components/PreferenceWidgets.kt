package app.kurozora.ui.screens.settings.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.repeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatByteSize
import app.kurozora.ui.R
import app.kurozora.ui.components.LocalHapticsEnabled
import app.kurozora.ui.components.performAppHaptic
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

val PrefsHorizontalPadding = 16.dp
val PrefsVerticalPadding = 16.dp
const val SecondaryItemAlpha = 0.78f

private const val DisabledItemAlpha = 0.38f

/**
 * Mihon-style search highlight pulse: briefly waits for scroll settle, then pulses
 * `colors.tint.copy(alpha = 0.14f)` with `repeatable(5, tween(200), RepeatMode.Reverse)` before fading cleanly.
 */
fun Modifier.highlightBackground(highlighted: Boolean): Modifier = composed {
    val colors = LocalKurozoraColors.current
    val pulseAlpha = remember { Animatable(0f) }

    LaunchedEffect(highlighted) {
        if (highlighted) {
            delay(150L)
            pulseAlpha.animateTo(
                targetValue = 1f,
                animationSpec = repeatable(
                    iterations = 5,
                    animation = tween(durationMillis = 200),
                    repeatMode = RepeatMode.Reverse,
                ),
            )
            pulseAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200),
            )
        } else {
            pulseAlpha.snapTo(0f)
        }
    }

    val tint = colors.tint
    this.drawBehind {
        val alpha = pulseAlpha.value
        if (alpha > 0f) {
            drawRect(color = tint.copy(alpha = 0.14f * alpha))
        }
    }
}

/**
 * Foundation preference row matching Mihon's exact geometry:
 * `56.dp` minimum height, `16.dp` horizontal & vertical padding, `24.dp` leading icon slot,
 * `16.sp` primary title, `0.78f` alpha `bodySmall` subcomponent, and trailing widget slot.
 */
@Composable
fun BasePreferenceWidget(
    modifier: Modifier = Modifier,
    title: String? = null,
    subcomponent: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    widget: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val contentAlpha = if (enabled) 1f else DisabledItemAlpha

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .highlightBackground(highlighted)
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = PrefsHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .padding(end = 16.dp)
                    .size(24.dp)
                    .alpha(contentAlpha),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = PrefsVerticalPadding)
                .alpha(contentAlpha),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            subcomponent?.invoke()
        }

        if (widget != null) {
            Box(
                modifier = Modifier
                    .padding(start = 16.dp)
                    .alpha(contentAlpha),
                contentAlignment = Alignment.CenterEnd,
            ) {
                widget()
            }
        }
    }
}

@Composable
fun TextPreferenceWidget(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    widget: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    BasePreferenceWidget(
        modifier = modifier,
        title = title,
        subcomponent = subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
            {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary.copy(alpha = SecondaryItemAlpha),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        },
        icon = when {
            iconRes != null -> {
                {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            icon != null -> {
                {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            else -> null
        },
        widget = widget,
        enabled = enabled,
        highlighted = highlighted,
        onClick = onClick,
    )
}

@Composable
fun SwitchPreferenceWidget(
    title: String,
    checked: Boolean,
    onCheckedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    TextPreferenceWidget(
        title = title,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        highlighted = highlighted,
        onClick = { onCheckedChanged(!checked) },
        modifier = modifier,
        widget = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.btnTintedText,
                    checkedTrackColor = colors.tint,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.bgTertiary,
                    uncheckedBorderColor = colors.borderPrimary,
                ),
            )
        },
    )
}

@Composable
fun <T> ListPreferenceWidget(
    title: String,
    value: T,
    entries: Map<T, String>,
    onValueChanged: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    var isDialogOpen by remember { mutableStateOf(false) }
    val resolvedSubtitle = subtitle ?: entries[value]

    TextPreferenceWidget(
        title = title,
        subtitle = resolvedSubtitle,
        icon = icon,
        enabled = enabled,
        highlighted = highlighted,
        onClick = { isDialogOpen = true },
        modifier = modifier,
    )

    if (isDialogOpen) {
        AlertDialog(
            onDismissRequest = { isDialogOpen = false },
            containerColor = colors.bgSecondary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textPrimary,
            title = {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = colors.borderPrimary)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        entries.entries.forEach { (entryKey, entryLabel) ->
                            val selected = entryKey == value
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onValueChanged(entryKey)
                                        isDialogOpen = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = null,
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = colors.tint,
                                        unselectedColor = colors.textSecondary,
                                    ),
                                )
                                Text(
                                    text = entryLabel,
                                    color = if (selected) colors.tint else colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = colors.borderPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = { isDialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.tint, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
fun <T> MultiSelectListPreferenceWidget(
    title: String,
    values: Set<T>,
    entries: Map<T, String>,
    onValuesChanged: (Set<T>) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    var isDialogOpen by remember { mutableStateOf(false) }

    val noneLabel = stringResource(R.string.parents_guide_severity_none)
    val resolvedSubtitle = subtitle ?: values
        .mapNotNull { entries[it] }
        .joinToString(", ")
        .ifBlank { noneLabel }

    TextPreferenceWidget(
        title = title,
        subtitle = resolvedSubtitle,
        icon = icon,
        enabled = enabled,
        highlighted = highlighted,
        onClick = { isDialogOpen = true },
        modifier = modifier,
    )

    if (isDialogOpen) {
        var draftSelection by remember(values) { mutableStateOf(values) }

        AlertDialog(
            onDismissRequest = { isDialogOpen = false },
            containerColor = colors.bgSecondary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textPrimary,
            title = {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = colors.borderPrimary)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        entries.entries.forEach { (entryKey, entryLabel) ->
                            val checked = entryKey in draftSelection
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        draftSelection = if (checked) {
                                            draftSelection - entryKey
                                        } else {
                                            draftSelection + entryKey
                                        }
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = colors.tint,
                                        uncheckedColor = colors.textSecondary,
                                        checkmarkColor = colors.btnTintedText,
                                    ),
                                )
                                Text(
                                    text = entryLabel,
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = colors.borderPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { isDialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onValuesChanged(draftSelection)
                        isDialogOpen = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok), color = colors.tint, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
fun SliderPreferenceWidget(
    title: String,
    value: Int,
    valueRange: IntRange,
    onValueChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueString: String = value.toString(),
    steps: Int = (valueRange.last - valueRange.first - 1).coerceAtLeast(0),
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    var lastHapticValue by remember(value) { mutableIntStateOf(value) }
    val contentAlpha = if (enabled) 1f else DisabledItemAlpha

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .highlightBackground(highlighted)
            .padding(horizontal = PrefsHorizontalPadding, vertical = 12.dp)
            .alpha(contentAlpha),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Normal,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary.copy(alpha = SecondaryItemAlpha),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }

            // Rounded value pill
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .background(colors.tint.copy(alpha = 0.16f))
                    .border(1.dp, colors.tint.copy(alpha = 0.45f), KurozoraDimens.ShapeFull)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = valueString,
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Slider(
            value = value.coerceIn(valueRange.first, valueRange.last).toFloat(),
            onValueChange = { raw ->
                val rounded = raw.roundToInt().coerceIn(valueRange.first, valueRange.last)
                if (rounded != lastHapticValue) {
                    lastHapticValue = rounded
                    performAppHaptic(haptic, hapticsEnabled, HapticFeedbackType.TextHandleMove)
                    onValueChanged(rounded)
                }
            },
            valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
            steps = steps.coerceAtLeast(0),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = colors.tint,
                activeTrackColor = colors.tint,
                inactiveTrackColor = colors.bgTertiary,
                activeTickColor = colors.btnTintedText.copy(alpha = 0.6f),
                inactiveTickColor = colors.textSecondary.copy(alpha = 0.4f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun EditTextPreferenceWidget(
    title: String,
    value: String,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    placeholder: String = "",
    icon: ImageVector? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    var isDialogOpen by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = subtitle ?: value.ifBlank { placeholder.ifBlank { null } },
        icon = icon,
        enabled = enabled,
        highlighted = highlighted,
        onClick = { isDialogOpen = true },
        modifier = modifier,
    )

    if (isDialogOpen) {
        var draftText by remember(value) { mutableStateOf(value) }
        val isBlankError = draftText.isBlank()

        AlertDialog(
            onDismissRequest = { isDialogOpen = false },
            containerColor = colors.bgSecondary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textPrimary,
            title = {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        singleLine = true,
                        isError = isBlankError,
                        placeholder = if (placeholder.isNotBlank()) {
                            { Text(placeholder, color = colors.textSecondary) }
                        } else {
                            null
                        },
                        trailingIcon = if (draftText.isNotEmpty()) {
                            {
                                IconButton(onClick = { draftText = "" }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Clear,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.tint,
                            unfocusedBorderColor = colors.borderPrimary,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.tint,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isBlankError) {
                        Text(
                            text = stringResource(R.string.pref_value_required),
                            color = colors.dangerRed,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { isDialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isBlankError,
                    onClick = {
                        val trimmed = draftText.trim()
                        if (trimmed.isNotBlank()) {
                            onConfirm(trimmed)
                            isDialogOpen = false
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_ok),
                        color = if (isBlankError) colors.textSecondary.copy(alpha = 0.5f) else colors.tint,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }
}

@Composable
fun PreferenceGroupHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = PrefsHorizontalPadding,
                end = PrefsHorizontalPadding,
                top = 14.dp,
                bottom = 8.dp,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = title,
            color = colors.tint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
        )
    }
}

@Composable
fun InfoPreferenceWidget(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PrefsHorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = SecondaryItemAlpha),
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary.copy(alpha = SecondaryItemAlpha),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun LogoHeader(
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.kurozora_logo),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(64.dp),
            )
        }
        HorizontalDivider(color = colors.borderPrimary)
    }
}

/**
 * Mihon-style device storage utilization bar (`12.dp` height) with `"X available / Y total"` caption.
 */
@Composable
fun StorageInfoBar(
    availableBytes: Long,
    totalBytes: Long,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val safeTotal = totalBytes.coerceAtLeast(0L)
    val safeAvailable = availableBytes.coerceIn(0L, safeTotal)
    val usedFraction = if (safeTotal > 0L) {
        ((safeTotal - safeAvailable).toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PrefsHorizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LinearProgressIndicator(
            progress = { usedFraction },
            color = colors.tint,
            trackColor = colors.bgTertiary,
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Text(
            text = "${formatByteSize(safeAvailable, locale)} / ${formatByteSize(safeTotal, locale)}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary.copy(alpha = SecondaryItemAlpha),
            fontSize = 12.sp,
        )
    }
}

/**
 * Mihon's signature horizontal `LazyRow` of `114.dp` `9:16` phone mockup theme preview cards.
 * Each preview card renders its own real [KurozoraColorTokens] palette with mini top bar,
 * mini 2:3 media cover + corner pill, mini bottom nav bar, selection check badge, and theme name.
 */
@Composable
fun AppThemeCarouselPreferenceWidget(
    selectedThemeId: String,
    onThemeSelected: (KurozoraColorTokens) -> Unit,
    modifier: Modifier = Modifier,
    themes: List<KurozoraColorTokens> = KurozoraThemes.AllPresetThemes,
) {
    val activeColors = LocalKurozoraColors.current

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = PrefsHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = themes,
            key = { it.id },
        ) { theme ->
            val isSelected = theme.id.equals(selectedThemeId, ignoreCase = true)
            Column(
                modifier = Modifier
                    .width(114.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onThemeSelected(theme) }
                    .padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.bgPrimary)
                        .border(
                            width = if (isSelected) 4.dp else 1.dp,
                            color = if (isSelected) activeColors.tint else theme.borderPrimary,
                            shape = RoundedCornerShape(14.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (isSelected) 6.dp else 5.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Mini top bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(theme.bgSecondary)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(theme.textPrimary.copy(alpha = 0.8f)),
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = stringResource(R.string.pref_selected_theme),
                                    tint = theme.tint,
                                    modifier = Modifier.size(14.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(theme.tint.copy(alpha = 0.85f)),
                                )
                            }
                        }

                        // Mini 2:3 media cover preview + corner pill
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                theme.bgSecondary,
                                                theme.bgTertiary,
                                            ),
                                        ),
                                    )
                                    .border(0.5.dp, theme.borderPrimary, RoundedCornerShape(6.dp))
                                    .padding(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .width(20.dp)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(theme.tint),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(theme.textPrimary.copy(alpha = 0.85f)),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(theme.textSecondary.copy(alpha = 0.65f)),
                            )
                        }

                        // Mini bottom navigation bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(theme.bgSecondary)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(theme.tint),
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(theme.textSecondary.copy(alpha = 0.55f)),
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(theme.textSecondary.copy(alpha = 0.55f)),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = theme.name,
                    color = if (isSelected) activeColors.tint else activeColors.textPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

/**
 * Renders a declarative `List<Preference>` inside a `LazyColumn` with `AnimatedVisibility` on
 * `item.enabled`, `12.dp` spacing between groups, and automatic scroll + highlight pulse when
 * navigated to from Settings Search via [highlightKey].
 */
@Composable
fun PreferenceScreenContent(
    preferences: List<Preference>,
    modifier: Modifier = Modifier,
    highlightKey: String? = null,
    onHighlightConsumed: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(bottom = 32.dp),
) {
    val listState = rememberLazyListState()
    val flattened = remember(preferences) { flattenPreferences(preferences) }
    var activeHighlightKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(highlightKey, flattened) {
        if (!highlightKey.isNullOrBlank()) {
            val targetIndex = findHighlightedPreferenceIndex(preferences, highlightKey)
            if (targetIndex >= 0) {
                listState.animateScrollToItem(targetIndex)
                activeHighlightKey = highlightKey
                delay(1_500L)
                activeHighlightKey = null
                onHighlightConsumed()
            } else {
                onHighlightConsumed()
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        items(
            items = flattened,
            key = { it.stableKey },
        ) { entry ->
            when (entry) {
                is PreferenceListEntry.GroupHeader -> {
                    PreferenceGroupHeader(title = entry.title)
                }
                is PreferenceListEntry.GroupSpacer -> {
                    Spacer(modifier = Modifier.height(12.dp))
                }
                is PreferenceListEntry.Item -> {
                    val item = entry.item
                    val isHighlighted = activeHighlightKey != null && activeHighlightKey == item.key
                    AnimatedVisibility(
                        visible = item.enabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        RenderPreferenceItem(
                            item = item,
                            highlighted = isHighlighted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderPreferenceItem(
    item: Preference.PreferenceItem,
    highlighted: Boolean,
) {
    when (item) {
        is Preference.PreferenceItem.TextPreference -> {
            TextPreferenceWidget(
                title = item.title,
                subtitle = item.subtitle,
                icon = item.icon,
                iconRes = item.iconRes,
                widget = item.widget,
                enabled = item.enabled,
                highlighted = highlighted,
                onClick = item.onClick,
            )
        }
        is Preference.PreferenceItem.SwitchPreference -> {
            SwitchPreferenceWidget(
                title = item.title,
                subtitle = item.subtitle,
                icon = item.icon,
                checked = item.checked,
                enabled = item.enabled,
                highlighted = highlighted,
                onCheckedChanged = item.onCheckedChanged,
            )
        }
        is Preference.PreferenceItem.ListPreference<*> -> {
            RenderListPreference(item = item, highlighted = highlighted)
        }
        is Preference.PreferenceItem.MultiSelectListPreference<*> -> {
            RenderMultiSelectPreference(item = item, highlighted = highlighted)
        }
        is Preference.PreferenceItem.SliderPreference -> {
            SliderPreferenceWidget(
                title = item.title,
                subtitle = item.subtitle,
                value = item.value,
                valueString = item.valueString,
                valueRange = item.valueRange,
                steps = item.steps,
                enabled = item.enabled,
                highlighted = highlighted,
                onValueChanged = item.onValueChanged,
            )
        }
        is Preference.PreferenceItem.EditTextPreference -> {
            EditTextPreferenceWidget(
                title = item.title,
                subtitle = item.subtitle,
                value = item.value,
                placeholder = item.placeholder,
                icon = item.icon,
                enabled = item.enabled,
                highlighted = highlighted,
                onConfirm = item.onConfirm,
            )
        }
        is Preference.PreferenceItem.InfoPreference -> {
            InfoPreferenceWidget(
                title = item.title,
                modifier = Modifier.highlightBackground(highlighted),
            )
        }
        is Preference.PreferenceItem.CustomPreference -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .highlightBackground(highlighted),
            ) {
                item.content()
            }
        }
    }
}

@Composable
private fun <T> RenderListPreference(
    item: Preference.PreferenceItem.ListPreference<T>,
    highlighted: Boolean,
) {
    ListPreferenceWidget(
        title = item.title,
        subtitle = item.subtitle,
        icon = item.icon,
        value = item.value,
        entries = item.entries,
        enabled = item.enabled,
        highlighted = highlighted,
        onValueChanged = item.onValueChanged,
    )
}

@Composable
private fun <T> RenderMultiSelectPreference(
    item: Preference.PreferenceItem.MultiSelectListPreference<T>,
    highlighted: Boolean,
) {
    MultiSelectListPreferenceWidget(
        title = item.title,
        subtitle = item.subtitle,
        icon = item.icon,
        values = item.values,
        entries = item.entries,
        enabled = item.enabled,
        highlighted = highlighted,
        onValuesChanged = item.onValuesChanged,
    )
}

/**
 * Mihon-style adaptive two-pane tablet container:
 * Left panel takes `(maxWidth / 2).coerceAtMost(420.dp)` with a subtly distinct surface,
 * separated by a 1dp divider from the right detail panel.
 */
@Composable
fun TwoPanelBox(
    startContent: @Composable () -> Unit,
    endContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val firstWidth = (maxWidth / 2).coerceAtMost(420.dp)
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(firstWidth)
                    .fillMaxHeight()
                    .background(colors.bgSecondary.copy(alpha = 0.45f)),
            ) {
                startContent()
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(colors.borderPrimary),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(colors.bgPrimary),
            ) {
                endContent()
            }
        }
    }
}
