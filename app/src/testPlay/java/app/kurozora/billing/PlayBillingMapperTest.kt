package app.kurozora.billing

import app.kurozora.core.billing.BillingErrorCode
import app.kurozora.core.billing.BillingRecurrence
import app.kurozora.core.billing.PlayBillingMapper
import app.kurozora.core.billing.PurchaseUpdate
import app.kurozora.core.billing.SubscriptionReplacementMode
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.OnPurchasesUpdatedSubResponseCode
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Play Billing → Kurozora billing types. Only runs for the `play` flavor. */
class PlayBillingMapperTest {

    private fun result(code: Int, sub: Int = OnPurchasesUpdatedSubResponseCode.NO_APPLICABLE_SUB_RESPONSE_CODE) =
        BillingResult.newBuilder()
            .setResponseCode(code)
            .setOnPurchasesUpdatedSubResponseCode(sub)
            .setDebugMessage("debug")
            .build()

    @Test
    fun responseCodesMapToKurozoraErrors() {
        val expected = mapOf(
            BillingResponseCode.BILLING_UNAVAILABLE to BillingErrorCode.BILLING_UNAVAILABLE,
            BillingResponseCode.SERVICE_UNAVAILABLE to BillingErrorCode.SERVICE_UNAVAILABLE,
            BillingResponseCode.SERVICE_DISCONNECTED to BillingErrorCode.SERVICE_DISCONNECTED,
            BillingResponseCode.NETWORK_ERROR to BillingErrorCode.NETWORK_ERROR,
            BillingResponseCode.ITEM_ALREADY_OWNED to BillingErrorCode.ITEM_ALREADY_OWNED,
            BillingResponseCode.ITEM_UNAVAILABLE to BillingErrorCode.ITEM_UNAVAILABLE,
            BillingResponseCode.ITEM_NOT_OWNED to BillingErrorCode.ITEM_NOT_OWNED,
            BillingResponseCode.FEATURE_NOT_SUPPORTED to BillingErrorCode.FEATURE_NOT_SUPPORTED,
            BillingResponseCode.DEVELOPER_ERROR to BillingErrorCode.DEVELOPER_ERROR,
            BillingResponseCode.ERROR to BillingErrorCode.ERROR,
        )
        expected.forEach { (play, ours) -> assertEquals(ours, PlayBillingMapper.toError(result(play)).code) }
        assertEquals("debug", PlayBillingMapper.toError(result(BillingResponseCode.ERROR)).debugMessage)
    }

    @Test
    fun declinedAndIneligibleComeFromSubResponseCodes() {
        assertEquals(
            BillingErrorCode.PAYMENT_DECLINED,
            PlayBillingMapper.toError(result(BillingResponseCode.ERROR, OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS)).code,
        )
        assertEquals(
            BillingErrorCode.USER_INELIGIBLE,
            PlayBillingMapper.toError(result(BillingResponseCode.ERROR, OnPurchasesUpdatedSubResponseCode.USER_INELIGIBLE)).code,
        )
    }

    @Test
    fun purchaseCallbackOutcomes() {
        assertEquals(PurchaseUpdate.Canceled, PlayBillingMapper.toPurchaseUpdate(result(BillingResponseCode.USER_CANCELED), null))
        val ok = PlayBillingMapper.toPurchaseUpdate(result(BillingResponseCode.OK), null)
        assertTrue(ok is PurchaseUpdate.Purchases && ok.purchases.isEmpty())
        val failed = PlayBillingMapper.toPurchaseUpdate(result(BillingResponseCode.NETWORK_ERROR), null)
        assertEquals(BillingErrorCode.NETWORK_ERROR, (failed as PurchaseUpdate.Failed).error.code)
    }

    @Test
    fun recurrenceAndReplacementModes() {
        assertEquals(BillingRecurrence.INFINITE, PlayBillingMapper.toRecurrence(ProductDetails.RecurrenceMode.INFINITE_RECURRING))
        assertEquals(BillingRecurrence.FINITE, PlayBillingMapper.toRecurrence(ProductDetails.RecurrenceMode.FINITE_RECURRING))
        assertEquals(BillingRecurrence.NON_RECURRING, PlayBillingMapper.toRecurrence(ProductDetails.RecurrenceMode.NON_RECURRING))
        assertEquals(ReplacementMode.CHARGE_PRORATED_PRICE, PlayBillingMapper.toReplacementMode(SubscriptionReplacementMode.CHARGE_PRORATED_PRICE))
        assertEquals(ReplacementMode.DEFERRED, PlayBillingMapper.toReplacementMode(SubscriptionReplacementMode.DEFERRED))
    }
}
