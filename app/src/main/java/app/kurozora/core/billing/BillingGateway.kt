package app.kurozora.core.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * The only door to the app store. `play` builds talk to Google Play Billing; the `foss` build and
 * mock mode use [NoOpBillingGateway] or [FakeBillingGateway].
 *
 * The gateway never acknowledges or consumes purchases: the backend does that after it has
 * verified the purchase and granted the entitlement (docs/play-billing-plan.md §6.1).
 */
interface BillingGateway {
    /** False when this build or device can never buy through a store (F-Droid build, no Play Store). */
    val isSupported: Boolean

    /** Results of purchase flows, including purchases Play completes later (pending → purchased). */
    val purchaseUpdates: SharedFlow<PurchaseUpdate>

    /** Connects if needed. Safe to call repeatedly; returns the reason when billing cannot be used. */
    suspend fun connect(): BillingResult<Unit>

    suspend fun queryCatalog(
        subscriptionIds: List<String>,
        oneTimeIds: List<String>,
    ): BillingResult<BillingCatalog>

    /** Purchases Play currently reports for this Google account (active subs, unconsumed items). */
    suspend fun queryOwnedPurchases(type: BillingProductType): BillingResult<List<BillingPurchase>>

    /**
     * Opens the store purchase sheet. Returns null once the sheet is shown; the outcome then
     * arrives on [purchaseUpdates]. Returns an error when the sheet could not be opened.
     */
    fun launchPurchase(activity: Activity?, request: PurchaseRequest): BillingError?

    /** Lets Play show its own payment-issue banner (grace period, account hold). Best effort. */
    fun showPaymentIssueMessages(activity: Activity?) = Unit

    fun disconnect()
}

/** For the F-Droid build and devices without the Play Store: everything reports unavailable. */
class NoOpBillingGateway(
    private val reason: BillingError = BillingError(BillingErrorCode.BILLING_UNAVAILABLE, "Billing is not part of this build"),
) : BillingGateway {
    private val updates = MutableSharedFlow<PurchaseUpdate>()

    override val isSupported: Boolean = false
    override val purchaseUpdates: SharedFlow<PurchaseUpdate> = updates.asSharedFlow()

    override suspend fun connect(): BillingResult<Unit> = BillingResult.Failure(reason)

    override suspend fun queryCatalog(
        subscriptionIds: List<String>,
        oneTimeIds: List<String>,
    ): BillingResult<BillingCatalog> = BillingResult.Failure(reason)

    override suspend fun queryOwnedPurchases(type: BillingProductType): BillingResult<List<BillingPurchase>> =
        BillingResult.Failure(reason)

    override fun launchPurchase(activity: Activity?, request: PurchaseRequest): BillingError = reason

    override fun disconnect() = Unit
}
