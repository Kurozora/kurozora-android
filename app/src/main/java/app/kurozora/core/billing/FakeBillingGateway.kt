package app.kurozora.core.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-memory store for unit tests and mock mode (`BuildConfig.USE_MOCK_KIT`). Purchases complete
 * instantly unless a scenario says otherwise; no money moves and nothing leaves the device.
 */
class FakeBillingGateway(
    var catalog: BillingCatalog = defaultCatalog(),
    override val isSupported: Boolean = true,
) : BillingGateway {

    /** What the next [launchPurchase] does. */
    enum class Scenario { SUCCESS, PENDING, CANCEL, DECLINE, ALREADY_OWNED }

    var nextScenario: Scenario = Scenario.SUCCESS
    var connectError: BillingError? = null
    val owned: MutableList<BillingPurchase> = mutableListOf()
    val launchedRequests: MutableList<PurchaseRequest> = mutableListOf()
    var disconnected: Boolean = false
        private set

    private val updates = MutableSharedFlow<PurchaseUpdate>(extraBufferCapacity = 16)
    override val purchaseUpdates: SharedFlow<PurchaseUpdate> = updates.asSharedFlow()

    private var tokenCounter = 0

    override suspend fun connect(): BillingResult<Unit> =
        connectError?.let { BillingResult.Failure(it) } ?: BillingResult.Success(Unit)

    override suspend fun queryCatalog(
        subscriptionIds: List<String>,
        oneTimeIds: List<String>,
    ): BillingResult<BillingCatalog> {
        connectError?.let { return BillingResult.Failure(it) }
        val wanted = (subscriptionIds + oneTimeIds).toSet()
        val products = catalog.products.filter { it.productId in wanted }
        return BillingResult.Success(
            BillingCatalog(
                products = products,
                unavailableProductIds = wanted - products.map { it.productId }.toSet(),
            )
        )
    }

    override suspend fun queryOwnedPurchases(type: BillingProductType): BillingResult<List<BillingPurchase>> {
        connectError?.let { return BillingResult.Failure(it) }
        return BillingResult.Success(owned.filter { it.productType == type })
    }

    override fun launchPurchase(activity: Activity?, request: PurchaseRequest): BillingError? {
        connectError?.let { return it }
        launchedRequests += request
        val update = when (nextScenario) {
            Scenario.SUCCESS -> PurchaseUpdate.Purchases(listOf(record(request, BillingPurchaseState.PURCHASED)))
            Scenario.PENDING -> PurchaseUpdate.Purchases(listOf(record(request, BillingPurchaseState.PENDING)))
            Scenario.CANCEL -> PurchaseUpdate.Canceled
            Scenario.DECLINE -> PurchaseUpdate.Failed(BillingError(BillingErrorCode.PAYMENT_DECLINED))
            Scenario.ALREADY_OWNED -> PurchaseUpdate.Failed(BillingError(BillingErrorCode.ITEM_ALREADY_OWNED))
        }
        updates.tryEmit(update)
        return null
    }

    /** Simulates Play finishing a pending payment (e.g. family approval or cash payment). */
    fun completePending(purchaseToken: String) {
        val index = owned.indexOfFirst { it.purchaseToken == purchaseToken }
        if (index < 0) return
        val completed = owned[index].copy(state = BillingPurchaseState.PURCHASED)
        owned[index] = completed
        updates.tryEmit(PurchaseUpdate.Purchases(listOf(completed)))
    }

    /** What the backend does after verifying: acknowledge a subscription or consume a tip. */
    fun markProcessedByServer(purchaseToken: String) {
        val index = owned.indexOfFirst { it.purchaseToken == purchaseToken }
        if (index < 0) return
        if (owned[index].productType == BillingProductType.ONE_TIME) {
            owned.removeAt(index)
        } else {
            owned[index] = owned[index].copy(isAcknowledged = true)
        }
    }

    override fun disconnect() {
        disconnected = true
    }

    private fun record(request: PurchaseRequest, state: BillingPurchaseState): BillingPurchase {
        tokenCounter += 1
        val purchase = BillingPurchase(
            purchaseToken = "fake-token-$tokenCounter",
            productIds = listOf(request.offer.productId),
            productType = request.offer.productType,
            state = state,
            isAcknowledged = false,
            isAutoRenewing = request.offer.productType == BillingProductType.SUBSCRIPTION,
            isSuspended = false,
            obfuscatedAccountId = request.obfuscatedAccountId,
            orderId = "GPA.FAKE-$tokenCounter",
            purchaseTimeMillis = 0L,
        )
        request.replacement?.let { replacement ->
            owned.removeAll { it.purchaseToken == replacement.oldPurchaseToken }
        }
        owned += purchase
        return purchase
    }

    companion object {
        private fun phase(price: String, micros: Long, period: String, recurrence: BillingRecurrence, cycles: Int = 0) =
            BillingPricePhase(price, micros, "USD", period, cycles, recurrence)

        /** Mirrors the planned Play Console setup with US prices (docs/play-billing-plan.md §5). */
        fun defaultCatalog(): BillingCatalog {
            val plans = listOf(
                Triple(PlusPlan.MONTHLY, phase("$3.99", 3_990_000, "P1M", BillingRecurrence.INFINITE), "P1W"),
                Triple(PlusPlan.SIX_MONTHS, phase("$10.99", 10_990_000, "P6M", BillingRecurrence.INFINITE), "P2W"),
                Triple(PlusPlan.YEARLY, phase("$17.99", 17_990_000, "P1Y", BillingRecurrence.INFINITE), "P2W"),
            )
            val plusOffers = plans.flatMap { (plan, recurring, trial) ->
                listOf(
                    BillingOffer(
                        productId = KurozoraProducts.PLUS_SUBSCRIPTION_ID,
                        productType = BillingProductType.SUBSCRIPTION,
                        basePlanId = plan.basePlanId,
                        offerId = null,
                        offerToken = "fake-offer-${plan.basePlanId}",
                        pricePhases = listOf(recurring),
                    ),
                    BillingOffer(
                        productId = KurozoraProducts.PLUS_SUBSCRIPTION_ID,
                        productType = BillingProductType.SUBSCRIPTION,
                        basePlanId = plan.basePlanId,
                        offerId = "trial-${trial.lowercase().removePrefix("p")}",
                        offerToken = "fake-offer-${plan.basePlanId}-trial",
                        pricePhases = listOf(phase("Free", 0, trial, BillingRecurrence.FINITE, cycles = 1), recurring),
                    ),
                )
            }
            val tipPrices = listOf(
                "$0.99" to 990_000L, "$2.99" to 2_990_000L, "$4.99" to 4_990_000L, "$9.99" to 9_990_000L,
                "$19.99" to 19_990_000L, "$49.99" to 49_990_000L, "$99.99" to 99_990_000L,
            )
            val tips = TipTier.entries.zip(tipPrices).map { (tier, price) ->
                BillingProduct(
                    productId = tier.productId,
                    type = BillingProductType.ONE_TIME,
                    title = tier.name.lowercase().replaceFirstChar { it.uppercase() } + " Tip",
                    description = "",
                    offers = listOf(
                        BillingOffer(
                            productId = tier.productId,
                            productType = BillingProductType.ONE_TIME,
                            basePlanId = null,
                            offerId = null,
                            offerToken = "fake-offer-${tier.name.lowercase()}",
                            pricePhases = listOf(phase(price.first, price.second, "", BillingRecurrence.NON_RECURRING)),
                        )
                    ),
                )
            }
            return BillingCatalog(
                products = listOf(
                    BillingProduct(
                        productId = KurozoraProducts.PLUS_SUBSCRIPTION_ID,
                        type = BillingProductType.SUBSCRIPTION,
                        title = "Kurozora+",
                        description = "",
                        offers = plusOffers,
                    )
                ) + tips,
            )
        }
    }
}
