package app.kurozora.ui.screens.subscription

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.billing.BillingPeriod
import app.kurozora.core.billing.KurozoraEntitlement
import app.kurozora.core.billing.PurchaseFlowState
import app.kurozora.core.billing.SyncSummary
import app.kurozora.core.billing.messageRes
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** A highlighted note above the purchase rows: current status, why buying is off, or what to do. */
@Composable
internal fun PurchaseStatusCard(
    title: String?,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.tint.copy(alpha = 0.10f))
            .border(1.dp, colors.tint.copy(alpha = 0.45f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (title != null) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = message,
            color = colors.textSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(KurozoraDimens.ShapeFull)
                    .background(colors.tint)
                    .clickable { onAction() }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    text = actionLabel,
                    color = colors.btnTintedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

/** The finished outcome of a purchase; nothing for idle or in-progress states. */
@Composable
internal fun PurchaseResultDialog(state: PurchaseFlowState, onDismiss: () -> Unit) {
    val (title, message) = when (state) {
        is PurchaseFlowState.Completed ->
            if (KurozoraEntitlement.PLUS in state.entitlements) {
                stringResource(R.string.purchase_done_plus_title) to stringResource(R.string.purchase_done_plus_message)
            } else {
                stringResource(R.string.purchase_done_tip_title) to stringResource(R.string.purchase_done_tip_message)
            }
        is PurchaseFlowState.AwaitingPayment ->
            stringResource(R.string.purchase_awaiting_payment_title) to stringResource(R.string.purchase_awaiting_payment_message)
        is PurchaseFlowState.Processing ->
            stringResource(R.string.purchase_processing_title) to stringResource(R.string.purchase_processing_message)
        is PurchaseFlowState.OwnedByOtherAccount ->
            stringResource(R.string.purchase_other_account_title) to stringResource(R.string.purchase_other_account_message)
        is PurchaseFlowState.Rejected ->
            stringResource(R.string.purchase_rejected_title) to stringResource(R.string.purchase_rejected_message)
        is PurchaseFlowState.Failed ->
            stringResource(R.string.purchase_failed_title) to stringResource(state.error.messageRes())
        PurchaseFlowState.Idle,
        is PurchaseFlowState.InProgress,
        is PurchaseFlowState.Verifying -> return
    }
    PurchaseAlert(title = title, message = message, onDismiss = onDismiss)
}

@Composable
internal fun SyncResultDialog(summary: SyncSummary, onDismiss: () -> Unit) {
    val lines = buildList {
        summary.error?.let { add(stringResource(it.messageRes())) }
        if (summary.granted > 0) {
            add(pluralStringResource(R.plurals.purchase_sync_granted, summary.granted, summary.granted))
        }
        if (summary.awaitingPayment > 0) add(stringResource(R.string.purchase_sync_awaiting_payment))
        if (summary.awaitingVerification > 0) add(stringResource(R.string.purchase_sync_processing))
        if (summary.ownedByOtherAccount > 0) add(stringResource(R.string.purchase_sync_other_account))
        if (isEmpty()) add(stringResource(R.string.purchase_sync_nothing))
    }
    PurchaseAlert(
        title = stringResource(R.string.plus_restore_purchase),
        message = lines.joinToString("\n\n"),
        onDismiss = onDismiss,
    )
}

@Composable
private fun PurchaseAlert(title: String, message: String, onDismiss: () -> Unit) {
    val colors = LocalKurozoraColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSecondary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(text = title, fontWeight = FontWeight.Bold) },
        text = { Text(text = message, lineHeight = 20.sp) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_ok), color = colors.tint, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/** "Includes a 1-week free trial" in the user's language, from Play's ISO period. */
@Composable
internal fun freeTrialText(period: BillingPeriod): String = when (period.unit) {
    BillingPeriod.Unit.DAY -> pluralStringResource(R.plurals.plus_trial_days, period.count, period.count)
    BillingPeriod.Unit.WEEK -> pluralStringResource(R.plurals.plus_trial_weeks, period.count, period.count)
    BillingPeriod.Unit.MONTH -> pluralStringResource(R.plurals.plus_trial_months, period.count, period.count)
    BillingPeriod.Unit.YEAR -> pluralStringResource(R.plurals.plus_trial_years, period.count, period.count)
}
