package app.kurozora.core.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.OnPurchasesUpdatedSubResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.InAppMessageParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import com.android.billingclient.api.BillingResult as PlayBillingResult

/**
 * Google Play Billing Library 9.x behind [BillingGateway]. Only compiled into the `play` flavor.
 *
 * - `enableAutoServiceReconnection()` keeps the connection alive, so [connect] only starts it once.
 * - Pending purchases are enabled for one-time products and prepaid plans (family approval, cash).
 * - This class never acknowledges or consumes: the backend does, after verifying the purchase.
 */
class PlayBillingGateway(context: Context) : BillingGateway {

    private val updates = MutableSharedFlow<PurchaseUpdate>(extraBufferCapacity = 16)
    override val purchaseUpdates: SharedFlow<PurchaseUpdate> = updates.asSharedFlow()
    override val isSupported: Boolean = true

    private val purchasesListener = PurchasesUpdatedListener { result, purchases ->
        updates.tryEmit(PlayBillingMapper.toPurchaseUpdate(result, purchases))
    }

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchasesListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private val connectMutex = Mutex()

    /** ProductDetails from the latest catalog query, keyed by offer token; Play needs the object to launch. */
    private val detailsByOfferToken = ConcurrentHashMap<String, ProductDetails>()

    override suspend fun connect(): BillingResult<Unit> = connectMutex.withLock {
        if (client.isReady) return@withLock BillingResult.Success(Unit)
        suspendCancellableCoroutine { continuation ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: PlayBillingResult) {
                    if (!continuation.isActive) return
                    continuation.resume(
                        if (result.responseCode == BillingResponseCode.OK) {
                            BillingResult.Success(Unit)
                        } else {
                            BillingResult.Failure(PlayBillingMapper.toError(result))
                        }
                    )
                }

                // Automatic service reconnection re-establishes the link on the next request.
                override fun onBillingServiceDisconnected() = Unit
            })
        }
    }

    override suspend fun queryCatalog(
        subscriptionIds: List<String>,
        oneTimeIds: List<String>,
    ): BillingResult<BillingCatalog> {
        when (val connected = connect()) {
            is BillingResult.Failure -> return connected
            is BillingResult.Success -> Unit
        }
        val products = mutableListOf<BillingProduct>()
        val unavailable = mutableSetOf<String>()
        // Play rejects queries that mix product types, so ask once per type.
        for ((ids, type) in listOf(subscriptionIds to ProductType.SUBS, oneTimeIds to ProductType.INAPP)) {
            if (ids.isEmpty()) continue
            when (val result = queryDetails(ids, type)) {
                is BillingResult.Failure -> return result
                is BillingResult.Success -> {
                    val (details, unfetched) = result.value
                    details.forEach { productDetails ->
                        val product = PlayBillingMapper.toProduct(productDetails)
                        product.offers.forEach { detailsByOfferToken[it.offerToken] = productDetails }
                        products += product
                    }
                    unavailable += unfetched
                }
            }
        }
        return BillingResult.Success(BillingCatalog(products, unavailable))
    }

    private suspend fun queryDetails(
        ids: List<String>,
        type: String,
    ): BillingResult<Pair<List<ProductDetails>, Set<String>>> {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                ids.map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(type)
                        .build()
                }
            )
            .build()
        // The listener form (not the ktx one) also reports products Play could not return.
        return suspendCancellableCoroutine { continuation ->
            client.queryProductDetailsAsync(params) { result, queryResult ->
                if (!continuation.isActive) return@queryProductDetailsAsync
                continuation.resume(
                    if (result.responseCode == BillingResponseCode.OK) {
                        BillingResult.Success(
                            queryResult.productDetailsList to
                                queryResult.unfetchedProductList.map { it.productId }.toSet()
                        )
                    } else {
                        BillingResult.Failure(PlayBillingMapper.toError(result))
                    }
                )
            }
        }
    }

    override suspend fun queryOwnedPurchases(type: BillingProductType): BillingResult<List<BillingPurchase>> {
        when (val connected = connect()) {
            is BillingResult.Failure -> return connected
            is BillingResult.Success -> Unit
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(if (type == BillingProductType.SUBSCRIPTION) ProductType.SUBS else ProductType.INAPP)
            .build()
        val result = client.queryPurchasesAsync(params)
        if (result.billingResult.responseCode != BillingResponseCode.OK) {
            return BillingResult.Failure(PlayBillingMapper.toError(result.billingResult))
        }
        return BillingResult.Success(result.purchasesList.map { PlayBillingMapper.toPurchase(it, type) })
    }

    override fun launchPurchase(activity: Activity?, request: PurchaseRequest): BillingError? {
        if (activity == null) return BillingError(BillingErrorCode.DEVELOPER_ERROR, "No activity to host the purchase sheet")
        val details = detailsByOfferToken[request.offer.offerToken]
            ?: return BillingError(BillingErrorCode.DEVELOPER_ERROR, "Offer not in the latest catalog; query it again")

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(request.offer.offerToken)
        request.replacement?.let { replacement ->
            productParams.setSubscriptionProductReplacementParams(
                SubscriptionProductReplacementParams.newBuilder()
                    .setOldProductId(replacement.oldProductId)
                    .setReplacementMode(PlayBillingMapper.toReplacementMode(replacement.mode))
                    .build()
            )
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams.build()))
            .setObfuscatedAccountId(request.obfuscatedAccountId)
        request.replacement?.let { replacement ->
            flowParams.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                    .setOldPurchaseToken(replacement.oldPurchaseToken)
                    .build()
            )
        }
        val result = client.launchBillingFlow(activity, flowParams.build())
        return if (result.responseCode == BillingResponseCode.OK) null else PlayBillingMapper.toError(result)
    }

    override fun showPaymentIssueMessages(activity: Activity?) {
        if (activity == null || !client.isReady) return
        client.showInAppMessages(
            activity,
            InAppMessageParams.newBuilder()
                .addInAppMessageCategoryToShow(InAppMessageParams.InAppMessageCategoryId.TRANSACTIONAL)
                .build(),
        ) { /* Play shows and dismisses the message itself. */ }
    }

    override fun disconnect() {
        detailsByOfferToken.clear()
        client.endConnection()
    }
}

/** Pure translation between Play Billing types and [BillingModels.kt]; unit-tested in `testPlay`. */
internal object PlayBillingMapper {

    @Suppress("DEPRECATION") // SERVICE_TIMEOUT: still sent by older Play Store versions.
    fun toError(result: PlayBillingResult): BillingError {
        val code = when (result.responseCode) {
            BillingResponseCode.BILLING_UNAVAILABLE -> BillingErrorCode.BILLING_UNAVAILABLE
            BillingResponseCode.SERVICE_UNAVAILABLE -> BillingErrorCode.SERVICE_UNAVAILABLE
            BillingResponseCode.SERVICE_DISCONNECTED -> BillingErrorCode.SERVICE_DISCONNECTED
            BillingResponseCode.SERVICE_TIMEOUT -> BillingErrorCode.SERVICE_TIMEOUT
            BillingResponseCode.NETWORK_ERROR -> BillingErrorCode.NETWORK_ERROR
            BillingResponseCode.ITEM_ALREADY_OWNED -> BillingErrorCode.ITEM_ALREADY_OWNED
            BillingResponseCode.ITEM_UNAVAILABLE -> BillingErrorCode.ITEM_UNAVAILABLE
            BillingResponseCode.ITEM_NOT_OWNED -> BillingErrorCode.ITEM_NOT_OWNED
            BillingResponseCode.FEATURE_NOT_SUPPORTED -> BillingErrorCode.FEATURE_NOT_SUPPORTED
            BillingResponseCode.DEVELOPER_ERROR -> BillingErrorCode.DEVELOPER_ERROR
            else -> when (result.onPurchasesUpdatedSubResponseCode) {
                OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS -> BillingErrorCode.PAYMENT_DECLINED
                OnPurchasesUpdatedSubResponseCode.USER_INELIGIBLE -> BillingErrorCode.USER_INELIGIBLE
                else -> BillingErrorCode.ERROR
            }
        }
        return BillingError(code, result.debugMessage.orEmpty())
    }

    fun toPurchaseUpdate(result: PlayBillingResult, purchases: List<Purchase>?): PurchaseUpdate = when {
        result.responseCode == BillingResponseCode.OK ->
            PurchaseUpdate.Purchases(purchases.orEmpty().map { toPurchase(it, typeOf(it)) })
        result.responseCode == BillingResponseCode.USER_CANCELED -> PurchaseUpdate.Canceled
        else -> PurchaseUpdate.Failed(toError(result))
    }

    private fun typeOf(purchase: Purchase): BillingProductType =
        if (purchase.productsList.any { it.productId in KurozoraProducts.subscriptionIds }) {
            BillingProductType.SUBSCRIPTION
        } else {
            BillingProductType.ONE_TIME
        }

    fun toPurchase(purchase: Purchase, type: BillingProductType): BillingPurchase = BillingPurchase(
        purchaseToken = purchase.purchaseToken,
        productIds = purchase.productsList.map { it.productId },
        productType = type,
        state = when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> BillingPurchaseState.PURCHASED
            Purchase.PurchaseState.PENDING -> BillingPurchaseState.PENDING
            else -> BillingPurchaseState.UNSPECIFIED
        },
        isAcknowledged = purchase.isAcknowledged,
        isAutoRenewing = purchase.productsList.any { it.isAutoRenewing == true },
        isSuspended = purchase.isSuspended,
        obfuscatedAccountId = purchase.accountIdentifiers?.obfuscatedAccountId,
        orderId = purchase.orderId,
        purchaseTimeMillis = purchase.purchaseTime,
    )

    fun toProduct(details: ProductDetails): BillingProduct {
        val type = if (details.productType == ProductType.SUBS) BillingProductType.SUBSCRIPTION else BillingProductType.ONE_TIME
        val offers = if (type == BillingProductType.SUBSCRIPTION) {
            details.subscriptionOfferDetails.orEmpty().map { offer ->
                BillingOffer(
                    productId = details.productId,
                    productType = type,
                    basePlanId = offer.basePlanId,
                    offerId = offer.offerId,
                    offerToken = offer.offerToken,
                    pricePhases = offer.pricingPhases.pricingPhaseList.map { phase ->
                        BillingPricePhase(
                            formattedPrice = phase.formattedPrice,
                            priceAmountMicros = phase.priceAmountMicros,
                            currencyCode = phase.priceCurrencyCode,
                            billingPeriod = phase.billingPeriod,
                            billingCycleCount = phase.billingCycleCount,
                            recurrence = toRecurrence(phase.recurrenceMode),
                        )
                    },
                    tags = offer.offerTags,
                )
            }
        } else {
            details.oneTimePurchaseOfferDetailsList.orEmpty().mapNotNull { offer ->
                // An option without a token cannot be launched; skip it rather than fail the catalog.
                val token = offer.offerToken ?: return@mapNotNull null
                BillingOffer(
                    productId = details.productId,
                    productType = type,
                    basePlanId = null,
                    offerId = offer.offerId,
                    offerToken = token,
                    pricePhases = listOf(
                        BillingPricePhase(
                            formattedPrice = offer.formattedPrice,
                            priceAmountMicros = offer.priceAmountMicros,
                            currencyCode = offer.priceCurrencyCode,
                            billingPeriod = "",
                            billingCycleCount = 0,
                            recurrence = BillingRecurrence.NON_RECURRING,
                        )
                    ),
                    tags = offer.offerTags.orEmpty(),
                )
            }
        }
        return BillingProduct(details.productId, type, details.name, details.description, offers)
    }

    fun toRecurrence(mode: Int): BillingRecurrence = when (mode) {
        ProductDetails.RecurrenceMode.INFINITE_RECURRING -> BillingRecurrence.INFINITE
        ProductDetails.RecurrenceMode.FINITE_RECURRING -> BillingRecurrence.FINITE
        else -> BillingRecurrence.NON_RECURRING
    }

    fun toReplacementMode(mode: SubscriptionReplacementMode): Int = when (mode) {
        SubscriptionReplacementMode.CHARGE_PRORATED_PRICE -> SubscriptionProductReplacementParams.ReplacementMode.CHARGE_PRORATED_PRICE
        SubscriptionReplacementMode.DEFERRED -> SubscriptionProductReplacementParams.ReplacementMode.DEFERRED
        SubscriptionReplacementMode.WITH_TIME_PRORATION -> SubscriptionProductReplacementParams.ReplacementMode.WITH_TIME_PRORATION
        SubscriptionReplacementMode.CHARGE_FULL_PRICE -> SubscriptionProductReplacementParams.ReplacementMode.CHARGE_FULL_PRICE
        SubscriptionReplacementMode.WITHOUT_PRORATION -> SubscriptionProductReplacementParams.ReplacementMode.WITHOUT_PRORATION
    }
}
