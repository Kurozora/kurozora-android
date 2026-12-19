package app.kurozora.ui.screens.detail.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.ViewingDateSupport
import app.kurozora.ui.R
import app.kurozora.ui.components.ChoiceChip
import app.kurozora.ui.components.ChoiceChipRow
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.ViewingDatePrecision
import kurozorakit.data.models.episode.viewing.EpisodeViewing

/** What the viewing editor is doing: adding viewings, or redating an existing one. */
sealed interface ViewingEditorMode {
    data object Add : ViewingEditorMode
    data class Edit(val viewing: EpisodeViewing) : ViewingEditorMode
}

/**
 * "Watch History" card of an episode: how many times the user watched it, each viewing with
 * its date, and controls to log a rewatch, redate or remove a viewing.
 */
@Composable
fun EpisodeViewingsSection(
    viewings: List<EpisodeViewing>?,
    isLoading: Boolean,
    isMutating: Boolean,
    onAdd: () -> Unit,
    onEdit: (EpisodeViewing) -> Unit,
    onDelete: (EpisodeViewing) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    Column(
        modifier = modifier
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.viewings_title),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                val count = viewings?.size ?: 0
                Text(
                    text = when {
                        viewings == null -> stringResource(R.string.viewings_loading)
                        count == 0 -> stringResource(R.string.viewings_none)
                        else -> pluralStringResource(R.plurals.viewings_watched_times, count, count)
                    },
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            }
            if (isLoading || isMutating) {
                CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                TextButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = colors.tint, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(if (viewings.isNullOrEmpty()) R.string.viewings_log else R.string.viewings_log_rewatch),
                        color = colors.tint,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        viewings.orEmpty().forEachIndexed { index, viewing ->
            val ordinal = viewings.orEmpty().size - index
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (ordinal == 1) stringResource(R.string.viewings_first_watch) else stringResource(R.string.viewings_rewatch_fmt, ordinal - 1),
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = ViewingDateSupport.label(viewing, locale) ?: stringResource(R.string.viewings_date_unknown),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = { onEdit(viewing) }, enabled = !isMutating) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.viewings_edit_date), tint = colors.textSecondary)
                }
                IconButton(onClick = { onDelete(viewing) }, enabled = !isMutating) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.viewings_remove), tint = colors.dangerRed)
                }
            }
        }
    }
}

/**
 * Dialog to pick when a viewing happened: an exact moment, a day, or an unknown date.
 * In [ViewingEditorMode.Add] it also asks how many times the episode was watched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewingEditorDialog(
    mode: ViewingEditorMode,
    onDismiss: () -> Unit,
    onConfirm: (precision: ViewingDatePrecision, watchedAt: Long?, times: Int) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val existing = (mode as? ViewingEditorMode.Edit)?.viewing
    val seedSeconds = existing?.attributes?.watchedAtTimestamp
    var precision by remember(mode) {
        mutableStateOf(existing?.attributes?.datePrecision ?: ViewingDatePrecision.EXACT)
    }
    var dateMillis by remember(mode) { mutableLongStateOf(ViewingDateSupport.pickerMillisFor(seedSeconds)) }
    val (seedHour, seedMinute) = remember(mode) { ViewingDateSupport.timeOf(seedSeconds) }
    var hour by remember(mode) { mutableIntStateOf(seedHour) }
    var minute by remember(mode) { mutableIntStateOf(seedMinute) }
    var times by remember(mode) { mutableIntStateOf(1) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val precisionChoices = listOf(
        ChoiceChip(ViewingDatePrecision.EXACT, stringResource(R.string.viewings_precision_exact)),
        ChoiceChip(ViewingDatePrecision.DAY, stringResource(R.string.viewings_precision_day)),
        ChoiceChip(ViewingDatePrecision.UNKNOWN, stringResource(R.string.viewings_precision_unknown)),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgPrimary,
        title = {
            Text(
                text = stringResource(if (existing == null) R.string.viewings_log else R.string.viewings_edit_date),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ChoiceChipRow(choices = precisionChoices, selected = precision, onSelected = { precision = it })
                if (precision != ViewingDatePrecision.UNKNOWN) {
                    val preview = remember(dateMillis, hour, minute, precision, locale) {
                        val seconds = ViewingDateSupport.watchedAtSeconds(precision, dateMillis, hour, minute)
                        val fake = EpisodeViewing(
                            id = "preview",
                            attributes = EpisodeViewing.Attributes(watchedAtTimestamp = seconds, datePrecision = precision),
                        )
                        ViewingDateSupport.label(fake, locale).orEmpty()
                    }
                    Text(text = preview, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showDatePicker = true }) {
                            Text(stringResource(R.string.viewings_pick_date), color = colors.tint)
                        }
                        if (precision == ViewingDatePrecision.EXACT) {
                            TextButton(onClick = { showTimePicker = true }) {
                                Text(stringResource(R.string.viewings_pick_time), color = colors.tint)
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.viewings_unknown_hint),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                }
                if (existing == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.viewings_times_label),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { times = (times - 1).coerceAtLeast(1) }, enabled = times > 1) {
                            Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.viewings_times_decrease), tint = colors.tint)
                        }
                        Text(text = "$times", color = colors.textPrimary, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { times = (times + 1).coerceAtMost(99) }, enabled = times < 99) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.viewings_times_increase), tint = colors.tint)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val seconds = ViewingDateSupport.clampToNow(
                    ViewingDateSupport.watchedAtSeconds(precision, dateMillis, hour, minute)
                )
                onConfirm(precision, seconds, times)
            }) {
                Text(stringResource(R.string.action_save), color = colors.tint, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
    )

    if (showDatePicker) {
        val todayMillis = remember { ViewingDateSupport.pickerMillisFor(null) }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { dateMillis = it }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_ok), color = colors.tint) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel), color = colors.textSecondary) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(initialHour = hour, initialMinute = minute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = colors.bgPrimary,
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    hour = timeState.hour
                    minute = timeState.minute
                    showTimePicker = false
                }) { Text(stringResource(R.string.action_ok), color = colors.tint) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.action_cancel), color = colors.textSecondary) }
            },
        )
    }
}
