package app.kurozora.core.billing

import androidx.annotation.StringRes
import app.kurozora.ui.R

/** User-facing text for a billing failure. Store debug messages are never shown. */
@StringRes
fun BillingError.messageRes(): Int = when (code) {
    BillingErrorCode.BILLING_UNAVAILABLE,
    BillingErrorCode.FEATURE_NOT_SUPPORTED -> R.string.billing_error_unavailable
    BillingErrorCode.SERVICE_UNAVAILABLE,
    BillingErrorCode.SERVICE_DISCONNECTED,
    BillingErrorCode.SERVICE_TIMEOUT -> R.string.billing_error_service
    BillingErrorCode.NETWORK_ERROR -> R.string.billing_error_network
    BillingErrorCode.ITEM_ALREADY_OWNED -> R.string.billing_error_already_owned
    BillingErrorCode.ITEM_UNAVAILABLE,
    BillingErrorCode.ITEM_NOT_OWNED -> R.string.billing_error_item_unavailable
    BillingErrorCode.PAYMENT_DECLINED -> R.string.billing_error_payment_declined
    BillingErrorCode.USER_INELIGIBLE -> R.string.billing_error_ineligible
    BillingErrorCode.DEVELOPER_ERROR,
    BillingErrorCode.ERROR -> R.string.billing_error_generic
}
