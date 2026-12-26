package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.poll.PollDraft
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * The poll card under the text, as on kurozora.app: two required and two optional options of at
 * most 25 characters, a length from 1 hour to 7 days, and a way to remove it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComposerPollEditor(
    poll: PollDraft,
    onOptionChange: (Int, String) -> Unit,
    onDurationChange: (Int) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(12.dp)
    val focusRequesters = remember(poll.options.size) { List(poll.options.size) { FocusRequester() } }
    val filledCount = poll.options.count { it.isNotBlank() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.borderPrimary, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.feed_poll_title),
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRemove) {
                Text(stringResource(R.string.feed_poll_remove), color = colors.dangerRed, fontWeight = FontWeight.Bold)
            }
        }

        poll.options.forEachIndexed { index, option ->
            val label = if (index < PollDraft.MIN_OPTIONS) {
                stringResource(R.string.feed_poll_option, index + 1)
            } else {
                stringResource(R.string.feed_poll_option_optional, index + 1)
            }
            OutlinedTextField(
                value = option,
                onValueChange = { onOptionChange(index, it) },
                label = { Text(label) },
                singleLine = true,
                suffix = {
                    Text(
                        text = "${option.length}/${PollDraft.MAX_OPTION_LENGTH}",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = if (index == poll.options.lastIndex) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = {
                        focusRequesters.getOrNull(index + 1)?.requestFocus()
                    },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.tint,
                    unfocusedBorderColor = colors.borderPrimary,
                    focusedLabelColor = colors.tint,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.tint,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequesters[index]),
            )
        }

        if (filledCount < PollDraft.MIN_OPTIONS) {
            Text(
                text = stringResource(R.string.feed_poll_min_options, PollDraft.MIN_OPTIONS),
                color = colors.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (poll.hasDuplicates) {
            Text(
                text = stringResource(R.string.feed_poll_duplicates),
                color = colors.dangerRed,
                fontSize = 13.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Text(
            text = stringResource(R.string.feed_poll_length),
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PollDraft.DURATIONS_MINUTES.forEach { minutes ->
                val selected = minutes == poll.durationMinutes
                Text(
                    text = stringResource(pollDurationLabel(minutes)),
                    color = if (selected) colors.btnTintedText else colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .background(if (selected) colors.tint else colors.bgSecondary, RoundedCornerShape(50))
                        .border(1.dp, if (selected) colors.tint else colors.borderPrimary, RoundedCornerShape(50))
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onDurationChange(minutes) })
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** The name of a poll length, such as "1 day". */
internal fun pollDurationLabel(minutes: Int): Int = when (minutes) {
    60 -> R.string.feed_poll_1_hour
    360 -> R.string.feed_poll_6_hours
    720 -> R.string.feed_poll_12_hours
    1440 -> R.string.feed_poll_1_day
    4320 -> R.string.feed_poll_3_days
    else -> R.string.feed_poll_7_days
}
