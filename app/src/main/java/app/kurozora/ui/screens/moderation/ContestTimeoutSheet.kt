package app.kurozora.ui.screens.moderation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalResources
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
import kurozorakit.data.models.user.timeout.Timeout
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.isConflict

@Composable
fun ContestTimeoutSheet(
    existingMessage: String?,
    kurozoraKit: KurozoraKit,
    onDismiss: () -> Unit,
    onSubmitted: (Timeout) -> Unit,
    onTimeoutGone: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    val isEditing = existingMessage != null
    var message by remember(existingMessage) { mutableStateOf(existingMessage.orEmpty()) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val isDirty = message != existingMessage.orEmpty()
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
                    text = stringResource(
                        if (isEditing) R.string.timeout_appeal_title_edit
                        else R.string.timeout_appeal_title_create
                    ),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(enabled = !isSubmitting, onClick = requestDismiss) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary,
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.timeout_appeal_prompt),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { updated ->
                        message = updated.take(TIMEOUT_APPEAL_MAX_LENGTH)
                        errorMessage = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp),
                    enabled = !isSubmitting,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.timeout_appeal_placeholder),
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.timeout_appeal_min_hint, TIMEOUT_APPEAL_MIN_LENGTH),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = isolateLtr("${message.length} / $TIMEOUT_APPEAL_MAX_LENGTH"),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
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
                    enabled = !isSubmitting,
                    shape = KurozoraDimens.ShapeLg,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.tint,
                        contentColor = colors.btnTintedText,
                    ),
                    onClick = {
                        when (validateAppealMessage(message)) {
                            AppealValidationError.TOO_SHORT -> {
                                errorMessage = resources.getString(
                                    R.string.timeout_appeal_min_error,
                                    TIMEOUT_APPEAL_MIN_LENGTH,
                                )
                                return@Button
                            }
                            AppealValidationError.TOO_LONG -> {
                                errorMessage = resources.getString(
                                    R.string.timeout_appeal_max_error,
                                    TIMEOUT_APPEAL_MAX_LENGTH,
                                )
                                return@Button
                            }
                            null -> Unit
                        }
                        val trimmed = message.trim()
                        isSubmitting = true
                        errorMessage = null
                        scope.launch {
                            val res = if (isEditing) {
                                kurozoraKit.user().updateTimeoutAppeal(trimmed)
                            } else {
                                kurozoraKit.user().submitTimeoutAppeal(trimmed)
                            }
                            isSubmitting = false
                            when (res) {
                                is Result.Success -> {
                                    val updated = res.data.data.firstOrNull()
                                    if (updated != null) {
                                        onSubmitted(updated)
                                    } else {
                                        onTimeoutGone()
                                    }
                                }
                                is Result.Error -> {
                                    when {
                                        res.error is KurozoraError.NotFoundError -> {
                                            errorMessage = ErrorMessageProvider.getDetailedMessage(res.error)
                                            onTimeoutGone()
                                        }
                                        res.error.isConflict -> {
                                            errorMessage = ErrorMessageProvider.getDetailedMessage(res.error)
                                            onTimeoutGone()
                                        }
                                        else -> {
                                            errorMessage = ErrorMessageProvider.getDetailedMessage(res.error)
                                        }
                                    }
                                }
                            }
                        }
                    },
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.btnTintedText,
                        )
                    } else {
                        Text(
                            text = stringResource(
                                if (isEditing) R.string.timeout_appeal_update
                                else R.string.timeout_appeal_submit
                            ),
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
