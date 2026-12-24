package app.kurozora.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

val DefaultReportReviewReasons = listOf(
    "Not a real review",
    "Spam or advertising",
    "Unmarked spoilers",
    "Unauthorized links",
    "Hate, harassment or threats",
    "Inappropriate content",
    "Something else"
)

val ParentalGuideReportReasons = listOf(
    "Inaccurate",
    "Unmarked spoiler",
    "Spam",
    "Inappropriate",
    "Other"
)

val UserReportReasons = listOf(
    "Spam or advertising",
    "Hate, harassment or threats",
    "Inappropriate content",
    "Impersonation or fake account",
    "Something else"
)

/**
 * `ReportReviewModal` (`#review-report`) forwarding both `reason` and `details` to the SDK
 * and surfacing real API errors inline without faking success.
 */
@Composable
fun ReportReviewModal(
    authorDisplayName: String,
    title: String = "Report Review",
    reasons: List<String> = DefaultReportReviewReasons,
    onDismiss: () -> Unit,
    onSubmit: suspend (reason: String, details: String) -> String?,
) {
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var isReasonMenuOpen by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf("") }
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
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val resolvedTitle = if (title == "Report Review") stringResource(R.string.report_review_title) else title
                Text(resolvedTitle, color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)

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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.report_reason), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable(enabled = !isSubmitting) { isReasonMenuOpen = true }
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(localizedReportReason(selectedReason), color = colors.textPrimary, fontSize = 13.sp)
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.report_reason),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = isReasonMenuOpen,
                            onDismissRequest = { isReasonMenuOpen = false },
                            modifier = Modifier
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        ) {
                            reasons.forEach { reason ->
                                DropdownMenuItem(
                                    text = { Text(localizedReportReason(reason), color = if (reason == selectedReason) colors.tint else colors.textPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        selectedReason = reason
                                        isReasonMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.report_details), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(106.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .padding(12.dp)
                    ) {
                        if (details.isEmpty()) {
                            Text(stringResource(R.string.report_details_placeholder), color = colors.textSecondary, fontSize = 13.sp)
                        }
                        BasicTextField(
                            value = details,
                            onValueChange = { if (!isSubmitting) details = it },
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(colors.tint),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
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
                            scope.launch {
                                val err = onSubmit(selectedReason, details.trim())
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
private fun localizedReportReason(canonicalReason: String): String = when (canonicalReason) {
    "Not a real review" -> stringResource(R.string.report_reason_not_review)
    "Spam or advertising" -> stringResource(R.string.report_reason_spam_ads)
    "Unmarked spoilers" -> stringResource(R.string.report_reason_spoilers)
    "Unauthorized links" -> stringResource(R.string.report_reason_links)
    "Piracy or unauthorized links" -> stringResource(R.string.report_reason_piracy_links)
    "Self-harm" -> stringResource(R.string.report_reason_self_harm)
    "Hate, harassment or threats" -> stringResource(R.string.report_reason_hate)
    "Inappropriate content" -> stringResource(R.string.report_reason_inappropriate_content)
    "Impersonation or fake account" -> stringResource(R.string.report_reason_impersonation)
    "Something else" -> stringResource(R.string.report_reason_something_else)
    "Inaccurate" -> stringResource(R.string.report_pg_inaccurate)
    "Unmarked spoiler" -> stringResource(R.string.report_pg_spoiler)
    "Spam" -> stringResource(R.string.report_pg_spam)
    "Inappropriate" -> stringResource(R.string.report_pg_inappropriate)
    "Other" -> stringResource(R.string.report_pg_other)
    else -> canonicalReason
}

/**
 * Reusable confirmation dialog for blocking a user directly from feed posts, reviews, or profiles.
 */
@Composable
fun BlockUserConfirmationDialog(
    username: String,
    isBlocking: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val safeName = username.ifBlank { stringResource(R.string.member_fallback_name) }
    Dialog(onDismissRequest = { if (!isBlocking) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.block_user_dialog_title, safeName),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.block_user_dialog_desc, safeName),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable(enabled = !isBlocking, onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (isBlocking) colors.dangerRed.copy(alpha = 0.55f) else colors.dangerRed)
                        .clickable(enabled = !isBlocking, onClick = onConfirm)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = if (isBlocking) stringResource(R.string.action_submitting) else stringResource(R.string.action_block),
                        color = androidx.compose.ui.graphics.Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
