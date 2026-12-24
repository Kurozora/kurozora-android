package app.kurozora.ui.screens.moderation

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.TimeoutDuration
import kurozorakit.data.enums.TimeoutReason
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.timeout.Timeout
import kurozorakit.shared.Result

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IssueTimeoutSheet(
    targetUser: User,
    kurozoraKit: KurozoraKit,
    onDismiss: () -> Unit,
    onIssued: (Timeout) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()

    var selectedDuration by remember { mutableStateOf(TimeoutDuration.oneHour) }
    var selectedReason by remember { mutableStateOf(TimeoutReason.spam) }
    var note by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val displayName = targetUser.attributes.username.ifBlank { targetUser.attributes.slug }
    val handle = targetUser.attributes.slug.ifBlank { targetUser.id }
    val isDirty = note.isNotBlank() ||
        selectedDuration != TimeoutDuration.oneHour ||
        selectedReason != TimeoutReason.spam

    val requestDismiss: () -> Unit = {
        if (!isSubmitting) {
            if (isDirty) showDiscardConfirm = true else onDismiss()
        }
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 720.dp)
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.timeout_issue_title),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(enabled = !isSubmitting, onClick = requestDismiss) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Target user summary
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        .padding(12.dp),
                ) {
                    Text(
                        text = displayName,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = isolateLtr("@$handle"),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }

                // Duration picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.timeout_issue_duration_label),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TimeoutDuration.entries.forEach { duration ->
                            val isSelected = selectedDuration == duration
                            val isPermanent = duration == TimeoutDuration.permanent
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (!isSubmitting) selectedDuration = duration
                                },
                                label = {
                                    Text(
                                        text = stringResource(duration.localizedLabelRes()),
                                        fontSize = 12.sp,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (isPermanent) colors.dangerRed.copy(alpha = 0.16f) else colors.tint.copy(alpha = 0.16f),
                                    selectedLabelColor = if (isPermanent) colors.dangerRed else colors.tint,
                                    labelColor = colors.textSecondary,
                                ),
                            )
                        }
                    }
                    if (selectedDuration == TimeoutDuration.permanent) {
                        Text(
                            text = stringResource(R.string.timeout_issue_permanent_warning),
                            color = colors.dangerRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // Reason picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.timeout_issue_reason_label),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TimeoutReason.entries.forEach { reason ->
                            FilterChip(
                                selected = selectedReason == reason,
                                onClick = {
                                    if (!isSubmitting) selectedReason = reason
                                },
                                label = {
                                    Text(
                                        text = stringResource(reason.localizedLabelRes()),
                                        fontSize = 12.sp,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.tint.copy(alpha = 0.16f),
                                    selectedLabelColor = colors.tint,
                                    labelColor = colors.textSecondary,
                                ),
                            )
                        }
                    }
                }

                // Required Moderator Note
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.timeout_issue_note_label),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { updated ->
                            note = updated.take(TIMEOUT_ISSUE_NOTE_MAX_LENGTH)
                            errorMessage = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 110.dp),
                        enabled = !isSubmitting,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.timeout_issue_note_placeholder),
                                color = colors.textSecondary,
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.tint,
                            unfocusedBorderColor = colors.borderPrimary,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.tint,
                            focusedContainerColor = colors.bgSecondary,
                            unfocusedContainerColor = colors.bgSecondary,
                        ),
                        shape = KurozoraDimens.ShapeLg,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.timeout_issue_note_visibility_hint),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                        )
                        Text(
                            text = isolateLtr("${note.length} / $TIMEOUT_ISSUE_NOTE_MAX_LENGTH"),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                        )
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = colors.dangerRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSubmitting && validateIssueTimeoutNote(note),
                    shape = KurozoraDimens.ShapeLg,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.dangerRed,
                        contentColor = Color.White,
                    ),
                    onClick = {
                        isSubmitting = true
                        errorMessage = null
                        scope.launch {
                            when (
                                val res = kurozoraKit.user().issueUserTimeout(
                                    userId = targetUser.id,
                                    duration = selectedDuration,
                                    reason = selectedReason,
                                    note = note.trim(),
                                )
                            ) {
                                is Result.Success -> {
                                    isSubmitting = false
                                    val issued = res.data.data.firstOrNull()
                                    if (issued != null) {
                                        onIssued(issued)
                                    } else {
                                        onDismiss()
                                    }
                                }
                                is Result.Error -> {
                                    isSubmitting = false
                                    errorMessage = ErrorMessageProvider.getDetailedMessage(res.error)
                                }
                            }
                        }
                    },
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.timeout_issue_submit),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = colors.bgSecondary,
            title = {
                Text(
                    text = stringResource(R.string.timeout_discard_title),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.timeout_discard_message),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardConfirm = false
                    onDismiss()
                }) {
                    Text(
                        text = stringResource(R.string.timeout_discard_confirm),
                        color = colors.dangerRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}
