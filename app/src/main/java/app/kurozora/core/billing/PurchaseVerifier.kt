package app.kurozora.core.billing

/** What the backend needs to verify one store purchase (docs/play-billing-plan.md §4, B1). */
data class VerificationRequest(
    val purchaseToken: String,
    val productId: String,
    val productType: BillingProductType,
)

/** The backend's answer to [VerificationRequest], in the client's terms. */
sealed interface VerificationOutcome {
    /**
     * The purchase is recorded and its entitlement granted. [processed] is false when the server
     * could not yet acknowledge (subscription) or consume (tip) it with Google, so it must be sent again.
     */
    data class Granted(val entitlements: Set<KurozoraEntitlement>, val processed: Boolean) : VerificationOutcome

    /** Google still reports the payment as pending; nothing is granted yet. */
    data object Pending : VerificationOutcome

    /** The purchase was made for a different Kurozora account and stays with it. */
    data object OwnedByOtherAccount : VerificationOutcome

    /** Google says the purchase is invalid, refunded or revoked. */
    data object Rejected : VerificationOutcome

    /** The backend could not be reached or failed (network, 5xx); try again later. */
    data class Unreachable(val reason: String) : VerificationOutcome
}

/**
 * Sends purchases to the backend, which verifies them with Google, grants entitlements and then
 * acknowledges or consumes them. The client never acknowledges or consumes by itself.
 */
interface PurchaseVerifier {
    /** False while there is no backend route to verify Play purchases; selling is then switched off. */
    val isAvailable: Boolean

    suspend fun verify(request: VerificationRequest): VerificationOutcome
}

/**
 * Live builds until the SDK ships `store().verifyGooglePlayPurchase` for B1 (plan §4, S1).
 * Selling without a server that can grant the entitlement would take money for nothing, so
 * [BillingCoordinator] reports purchases as unavailable while this verifier is in place.
 */
class UnavailablePurchaseVerifier : PurchaseVerifier {
    override val isAvailable: Boolean = false

    override suspend fun verify(request: VerificationRequest): VerificationOutcome =
        VerificationOutcome.Unreachable("Google Play verification is not available yet")
}

/**
 * In-memory backend for tests and mock mode. By default it grants every purchase and, like the
 * real server, acknowledges or consumes it in [gateway].
 */
class FakePurchaseVerifier(
    private val gateway: FakeBillingGateway? = null,
    override val isAvailable: Boolean = true,
) : PurchaseVerifier {

    /** When set, returned for every request instead of granting. */
    var scriptedOutcome: VerificationOutcome? = null
    val requests: MutableList<VerificationRequest> = mutableListOf()

    override suspend fun verify(request: VerificationRequest): VerificationOutcome {
        requests += request
        scriptedOutcome?.let { return it }
        gateway?.markProcessedByServer(request.purchaseToken)
        val entitlement = KurozoraProducts.entitlementFor(request.productId)
        return VerificationOutcome.Granted(setOfNotNull(entitlement), processed = true)
    }
}
