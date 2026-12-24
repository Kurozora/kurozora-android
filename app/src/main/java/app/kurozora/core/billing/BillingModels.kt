package app.kurozora.core.billing

/**
 * Store-agnostic billing types. Nothing here imports Google Play Billing, so the F-Droid ("foss")
 * build compiles without it and all billing logic stays testable on the plain JVM.
 */

enum class BillingProductType { SUBSCRIPTION, ONE_TIME }

/** How a pricing phase repeats, mirroring Play's `RecurrenceMode`. */
enum class BillingRecurrence { INFINITE, FINITE, NON_RECURRING }

data class BillingPricePhase(
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val currencyCode: String,
    /** ISO-8601 period such as `P1W`, `P1M`, `P6M`, `P1Y`; blank for one-time products. */
    val billingPeriod: String,
    val billingCycleCount: Int,
    val recurrence: BillingRecurrence,
) {
    val isFree: Boolean get() = priceAmountMicros == 0L
}

/**
 * One purchasable option. For subscriptions this is a base plan (offerId == null) or an offer on
 * a base plan; for one-time products it is the single purchase option.
 */
data class BillingOffer(
    val productId: String,
    val productType: BillingProductType,
    val basePlanId: String?,
    val offerId: String?,
    /** Opaque token Play needs to launch this exact offer; never shown or persisted. */
    val offerToken: String,
    val pricePhases: List<BillingPricePhase>,
    val tags: List<String> = emptyList(),
) {
    /** The phase the user keeps paying after any trial or intro phase. */
    val recurringPhase: BillingPricePhase?
        get() = pricePhases.lastOrNull()

    val freeTrialPhase: BillingPricePhase?
        get() = pricePhases.firstOrNull { it.isFree && it.recurrence != BillingRecurrence.INFINITE }
}

data class BillingProduct(
    val productId: String,
    val type: BillingProductType,
    val title: String,
    val description: String,
    val offers: List<BillingOffer>,
)

data class BillingCatalog(
    val products: List<BillingProduct>,
    /** Products the store could not return (not set up, not available in the country, …). */
    val unavailableProductIds: Set<String> = emptySet(),
) {
    fun product(productId: String): BillingProduct? = products.firstOrNull { it.productId == productId }
}

enum class BillingPurchaseState { PURCHASED, PENDING, UNSPECIFIED }

data class BillingPurchase(
    val purchaseToken: String,
    val productIds: List<String>,
    val productType: BillingProductType,
    val state: BillingPurchaseState,
    val isAcknowledged: Boolean,
    val isAutoRenewing: Boolean,
    /** Paused or on-hold subscription returned by Play; never grants access. */
    val isSuspended: Boolean,
    /** The Kurozora user UUID passed at purchase time (`setObfuscatedAccountId`), if any. */
    val obfuscatedAccountId: String?,
    val orderId: String?,
    val purchaseTimeMillis: Long,
) {
    /** Needs the backend to verify and then acknowledge (subscription) or consume (one-time). */
    val needsServerProcessing: Boolean
        get() = state == BillingPurchaseState.PURCHASED && !isAcknowledged

    fun belongsTo(accountId: String?): Boolean =
        !accountId.isNullOrBlank() && obfuscatedAccountId == accountId
}

/** Billing failures in Kurozora's own terms, mapped from store response codes. */
enum class BillingErrorCode {
    /** No Play Store, an outdated one, the F-Droid build, or Play blocked (e.g. kids mode). */
    BILLING_UNAVAILABLE,
    SERVICE_UNAVAILABLE,
    SERVICE_DISCONNECTED,
    SERVICE_TIMEOUT,
    NETWORK_ERROR,
    ITEM_ALREADY_OWNED,
    ITEM_UNAVAILABLE,
    ITEM_NOT_OWNED,
    FEATURE_NOT_SUPPORTED,
    PAYMENT_DECLINED,
    USER_INELIGIBLE,
    /** Our own bug (bad params, stale ProductDetails); logged, shown as a generic error. */
    DEVELOPER_ERROR,
    ERROR,
}

data class BillingError(
    val code: BillingErrorCode,
    /** Store debug text for logs only; never shown to users. */
    val debugMessage: String = "",
) {
    /** Worth a "Try again" button: the same request may succeed later. */
    val isRetryable: Boolean
        get() = code in setOf(
            BillingErrorCode.SERVICE_UNAVAILABLE,
            BillingErrorCode.SERVICE_DISCONNECTED,
            BillingErrorCode.SERVICE_TIMEOUT,
            BillingErrorCode.NETWORK_ERROR,
            BillingErrorCode.ERROR,
        )
}

sealed interface BillingResult<out T> {
    data class Success<T>(val value: T) : BillingResult<T>
    data class Failure(val error: BillingError) : BillingResult<Nothing>
}

/** What came back from the store after a purchase flow, delivered on [BillingGateway.purchaseUpdates]. */
sealed interface PurchaseUpdate {
    data class Purchases(val purchases: List<BillingPurchase>) : PurchaseUpdate
    data object Canceled : PurchaseUpdate
    data class Failed(val error: BillingError) : PurchaseUpdate
}

/** How Play should switch an existing subscription to another base plan. */
enum class SubscriptionReplacementMode {
    /** Upgrade: charge the price difference for the rest of the period, switch now. */
    CHARGE_PRORATED_PRICE,

    /** Downgrade: switch at the next renewal. */
    DEFERRED,

    WITH_TIME_PRORATION,
    CHARGE_FULL_PRICE,
    WITHOUT_PRORATION,
}

data class SubscriptionReplacement(
    val oldProductId: String,
    val oldPurchaseToken: String,
    val mode: SubscriptionReplacementMode,
)

data class PurchaseRequest(
    val offer: BillingOffer,
    /** Kurozora user UUID; binds the purchase to the account on the backend. */
    val obfuscatedAccountId: String,
    val replacement: SubscriptionReplacement? = null,
)
