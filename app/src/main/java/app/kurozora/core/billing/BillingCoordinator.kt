package app.kurozora.core.billing

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The signed-in Kurozora account purchases are made for. [userUuid] is sent to Play as the obfuscated account ID. */
data class BillingAccount(val accountId: String, val userUuid: String)

/** The purchase the user is going through right now, for the purchase screens to render. */
sealed interface PurchaseFlowState {
    data object Idle : PurchaseFlowState

    /** The Play sheet is open or about to open. */
    data class InProgress(val productId: String) : PurchaseFlowState

    /** Paid; waiting for the backend to confirm. */
    data class Verifying(val productId: String) : PurchaseFlowState

    /** Google is waiting for the payment (family approval, cash). Nothing is granted yet. */
    data class AwaitingPayment(val productId: String) : PurchaseFlowState

    /** Paid, but the backend was unreachable; it is retried in the background. Not a fake success. */
    data class Processing(val productId: String) : PurchaseFlowState

    /** The backend granted the entitlement. */
    data class Completed(val productId: String, val entitlements: Set<KurozoraEntitlement>) : PurchaseFlowState

    /** The purchase belongs to another Kurozora account on this Google account. */
    data class OwnedByOtherAccount(val productId: String) : PurchaseFlowState

    /** Google reported the purchase as invalid or refunded. */
    data class Rejected(val productId: String) : PurchaseFlowState

    data class Failed(val error: BillingError) : PurchaseFlowState
}

data class BillingState(
    /** Null until known: false in the F-Droid build, without Play, or while the backend can't verify. */
    val isAvailable: Boolean? = null,
    val catalog: BillingCatalog? = null,
    val isCatalogLoading: Boolean = false,
    val catalogError: BillingError? = null,
    val purchase: PurchaseFlowState = PurchaseFlowState.Idle,
    /** Products the user paid for or started paying for that the backend has not finished with. */
    val pendingProductIds: Set<String> = emptySet(),
    val isSyncing: Boolean = false,
    /** This account's Kurozora+ subscription in Google Play, from the last sync (Play has no base plan here). */
    val activeSubscription: BillingPurchase? = null,
    /** This Google account already pays for Kurozora+ on another Kurozora account. */
    val subscriptionOwnedByOtherAccount: Boolean = false,
)

enum class SyncReason { ACCOUNT_CHANGED, APP_RESUMED, USER_REQUESTED, ALREADY_OWNED, BACKGROUND }

/** What one "Sync Purchases" pass did, for the screen to report and the worker to decide on retrying. */
data class SyncSummary(
    val granted: Int = 0,
    val awaitingPayment: Int = 0,
    val awaitingVerification: Int = 0,
    val ownedByOtherAccount: Int = 0,
    val rejected: Int = 0,
    val error: BillingError? = null,
    val skipped: Boolean = false,
) {
    /** The background worker should run again: something paid is still not confirmed. */
    val needsRetry: Boolean
        get() = awaitingVerification > 0 || (error?.isRetryable == true)
}

/** Schedules [PurchaseVerificationWorker]; abstracted so unit tests need no WorkManager. */
interface VerificationScheduler {
    fun schedule()
    fun cancel()
}

/**
 * Single entry point for buying on Android (docs/play-billing-plan.md §6): catalog, purchase,
 * backend verification, pending payments and "Sync Purchases". Entitlements only ever come from
 * the backend (§11/2); after a grant, [entitlementsChanged] fires so the app reloads `/v1/me`.
 */
class BillingCoordinator(
    private val gateway: BillingGateway,
    private val verifier: PurchaseVerifier,
    private val pendingStore: PendingPurchaseStore,
    private val scheduler: VerificationScheduler,
    accounts: Flow<BillingAccount?>,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(BillingState())
    val state: StateFlow<BillingState> = _state.asStateFlow()

    private val _entitlementsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val entitlementsChanged: SharedFlow<Unit> = _entitlementsChanged.asSharedFlow()

    private val syncMutex = Mutex()
    private val inFlightMutex = Mutex()
    private val inFlightTokens = mutableSetOf<String>()

    @Volatile
    private var account: BillingAccount? = null

    val isAvailable: Boolean
        get() = gateway.isSupported && verifier.isAvailable

    init {
        _state.update { it.copy(isAvailable = if (isAvailable) null else false) }
        scope.launch {
            gateway.purchaseUpdates.collect { handleUpdate(it) }
        }
        scope.launch {
            accounts.distinctUntilChanged().collect { next ->
                account = next
                _state.update {
                    it.copy(
                        purchase = PurchaseFlowState.Idle,
                        pendingProductIds = next?.let { acc -> pendingIds(acc) }.orEmpty(),
                        activeSubscription = null,
                        subscriptionOwnedByOtherAccount = false,
                    )
                }
                if (next == null) scheduler.cancel() else sync(SyncReason.ACCOUNT_CHANGED)
            }
        }
    }

    /** Loads prices from Play. Call when a purchase screen opens; results are not cached for long. */
    suspend fun loadCatalog() {
        if (!isAvailable) {
            _state.update { it.copy(isAvailable = false, catalogError = unavailableError()) }
            return
        }
        _state.update { it.copy(isCatalogLoading = true, catalogError = null) }
        when (val result = gateway.queryCatalog(KurozoraProducts.subscriptionIds, KurozoraProducts.oneTimeIds)) {
            is BillingResult.Success -> _state.update {
                it.copy(isAvailable = true, catalog = result.value, isCatalogLoading = false)
            }
            is BillingResult.Failure -> _state.update {
                it.copy(
                    isAvailable = if (result.error.code == BillingErrorCode.BILLING_UNAVAILABLE) false else it.isAvailable,
                    isCatalogLoading = false,
                    catalogError = result.error,
                )
            }
        }
    }

    /**
     * Opens the Play purchase sheet for [offer]. Returns an error when it could not be shown;
     * the outcome otherwise arrives through [state].
     */
    fun purchase(activity: Activity?, offer: BillingOffer, replacement: SubscriptionReplacement? = null): BillingError? {
        val current = account
        val error = when {
            !isAvailable -> unavailableError()
            current == null -> BillingError(BillingErrorCode.DEVELOPER_ERROR, "Sign in before purchasing")
            _state.value.purchase is PurchaseFlowState.InProgress ||
                _state.value.purchase is PurchaseFlowState.Verifying -> return null
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(purchase = PurchaseFlowState.Failed(error)) }
            return error
        }
        _state.update { it.copy(purchase = PurchaseFlowState.InProgress(offer.productId)) }
        val launchError = gateway.launchPurchase(activity, PurchaseRequest(offer, current!!.userUuid, replacement))
        if (launchError != null) {
            _state.update { it.copy(purchase = PurchaseFlowState.Failed(launchError)) }
        }
        return launchError
    }

    /** The screen showed the result; go back to idle. */
    fun dismissPurchaseResult() {
        _state.update { it.copy(purchase = PurchaseFlowState.Idle) }
    }

    /** Shows Play's own message for a declined renewal (grace period, account hold). */
    fun showPaymentIssueMessages(activity: Activity?) {
        if (isAvailable && account != null) gateway.showPaymentIssueMessages(activity)
    }

    /**
     * "Sync Purchases": sends every paid purchase of this account that the backend has not
     * finished with to the backend, and remembers pending ones. Play has no "restore"; this is it.
     */
    suspend fun sync(reason: SyncReason): SyncSummary {
        val current = account ?: return SyncSummary(skipped = true)
        if (!isAvailable) return SyncSummary(skipped = true, error = unavailableError())
        return syncMutex.withLock {
            _state.update { it.copy(isSyncing = true) }
            try {
                syncLocked(current)
            } finally {
                _state.update { it.copy(isSyncing = false, pendingProductIds = pendingIds(current)) }
            }
        }.also { summary ->
            // The background worker retries by itself; it must not re-enqueue or cancel its own run.
            if (reason != SyncReason.BACKGROUND) {
                if (summary.needsRetry) scheduler.schedule() else scheduler.cancel()
            }
        }
    }

    private suspend fun syncLocked(current: BillingAccount): SyncSummary {
        val owned = mutableListOf<BillingPurchase>()
        var queryError: BillingError? = null
        for (type in BillingProductType.entries) {
            when (val result = gateway.queryOwnedPurchases(type)) {
                is BillingResult.Success -> owned += result.value
                is BillingResult.Failure -> queryError = result.error
            }
        }
        // Play is the source of truth; forget tokens it no longer has (refunded, consumed, expired).
        if (queryError == null) {
            pendingStore.retainTokens(current.accountId, owned.map { it.purchaseToken }.toSet())
        }

        if (queryError == null) {
            val subscriptions = owned.filter {
                it.productType == BillingProductType.SUBSCRIPTION && it.state == BillingPurchaseState.PURCHASED
            }
            _state.update { state ->
                state.copy(
                    activeSubscription = subscriptions.firstOrNull { it.belongsTo(current.userUuid) },
                    subscriptionOwnedByOtherAccount = subscriptions.any {
                        it.obfuscatedAccountId != null && !it.belongsTo(current.userUuid)
                    },
                )
            }
        }

        var summary = SyncSummary(error = queryError)
        for (purchase in owned) {
            if (!purchase.belongsTo(current.userUuid)) {
                if (purchase.state == BillingPurchaseState.PURCHASED && purchase.obfuscatedAccountId != null) {
                    summary = summary.copy(ownedByOtherAccount = summary.ownedByOtherAccount + 1)
                }
                continue
            }
            when (purchase.state) {
                BillingPurchaseState.PENDING -> {
                    remember(current, purchase, PendingPurchaseRecord.State.AWAITING_PAYMENT)
                    summary = summary.copy(awaitingPayment = summary.awaitingPayment + 1)
                }
                BillingPurchaseState.PURCHASED -> if (purchase.needsServerProcessing) {
                    summary = when (val outcome = verify(current, purchase) ?: continue) {
                        is VerificationOutcome.Granted -> summary.copy(
                            granted = summary.granted + 1,
                            // Granted but not yet acknowledged/consumed with Google: send again later.
                            awaitingVerification = summary.awaitingVerification + if (outcome.processed) 0 else 1,
                        )
                        VerificationOutcome.Pending -> summary.copy(awaitingPayment = summary.awaitingPayment + 1)
                        VerificationOutcome.OwnedByOtherAccount -> summary.copy(ownedByOtherAccount = summary.ownedByOtherAccount + 1)
                        VerificationOutcome.Rejected -> summary.copy(rejected = summary.rejected + 1)
                        is VerificationOutcome.Unreachable -> summary.copy(awaitingVerification = summary.awaitingVerification + 1)
                    }
                }
                BillingPurchaseState.UNSPECIFIED -> Unit
            }
        }
        return summary
    }

    private suspend fun handleUpdate(update: PurchaseUpdate) {
        when (update) {
            PurchaseUpdate.Canceled -> _state.update { it.copy(purchase = PurchaseFlowState.Idle) }
            is PurchaseUpdate.Failed -> {
                _state.update { it.copy(purchase = PurchaseFlowState.Failed(update.error)) }
                if (update.error.code == BillingErrorCode.ITEM_ALREADY_OWNED) {
                    scope.launch { sync(SyncReason.ALREADY_OWNED) }
                }
            }
            is PurchaseUpdate.Purchases -> {
                val current = account ?: return
                for (purchase in update.purchases) {
                    val productId = purchase.productIds.firstOrNull() ?: continue
                    if (!purchase.belongsTo(current.userUuid)) {
                        _state.update { it.copy(purchase = PurchaseFlowState.OwnedByOtherAccount(productId)) }
                        continue
                    }
                    when (purchase.state) {
                        BillingPurchaseState.PENDING -> {
                            remember(current, purchase, PendingPurchaseRecord.State.AWAITING_PAYMENT)
                            _state.update { it.copy(purchase = PurchaseFlowState.AwaitingPayment(productId)) }
                        }
                        BillingPurchaseState.PURCHASED -> {
                            if (!purchase.needsServerProcessing) continue
                            _state.update { it.copy(purchase = PurchaseFlowState.Verifying(productId)) }
                            val outcome = verify(current, purchase) ?: continue
                            _state.update {
                                it.copy(
                                    purchase = outcome.toFlowState(productId),
                                    activeSubscription = if (
                                        outcome is VerificationOutcome.Granted &&
                                        purchase.productType == BillingProductType.SUBSCRIPTION
                                    ) purchase else it.activeSubscription,
                                )
                            }
                            if (outcome is VerificationOutcome.Unreachable ||
                                (outcome is VerificationOutcome.Granted && !outcome.processed)
                            ) {
                                scheduler.schedule()
                            }
                        }
                        BillingPurchaseState.UNSPECIFIED -> Unit
                    }
                }
                _state.update { it.copy(pendingProductIds = pendingIds(current)) }
            }
        }
    }

    /** Sends one purchase to the backend; null when another pass is already verifying this token. */
    private suspend fun verify(current: BillingAccount, purchase: BillingPurchase): VerificationOutcome? {
        val token = purchase.purchaseToken
        val productId = purchase.productIds.firstOrNull() ?: return null
        val claimed = inFlightMutex.withLock { inFlightTokens.add(token) }
        if (!claimed) return null
        try {
            // Remember first, so a crash or process death mid-request still leaves a record to retry.
            remember(current, purchase, PendingPurchaseRecord.State.AWAITING_VERIFICATION)
            val outcome = verifier.verify(VerificationRequest(token, productId, purchase.productType))
            when (outcome) {
                is VerificationOutcome.Granted -> {
                    if (outcome.processed) pendingStore.remove(current.accountId, token)
                    _entitlementsChanged.tryEmit(Unit)
                }
                VerificationOutcome.Pending ->
                    remember(current, purchase, PendingPurchaseRecord.State.AWAITING_PAYMENT)
                VerificationOutcome.OwnedByOtherAccount,
                VerificationOutcome.Rejected -> pendingStore.remove(current.accountId, token)
                is VerificationOutcome.Unreachable -> Unit // Stays AWAITING_VERIFICATION for the worker.
            }
            return outcome
        } finally {
            inFlightMutex.withLock { inFlightTokens.remove(token) }
        }
    }

    private fun remember(current: BillingAccount, purchase: BillingPurchase, state: PendingPurchaseRecord.State) {
        val productId = purchase.productIds.firstOrNull() ?: return
        pendingStore.upsert(current.accountId, purchase.purchaseToken, productId, purchase.productType, state)
    }

    private fun pendingIds(current: BillingAccount): Set<String> =
        pendingStore.load(current.accountId).map { it.productId }.toSet()

    private fun unavailableError() = BillingError(
        BillingErrorCode.BILLING_UNAVAILABLE,
        if (!gateway.isSupported) "Billing is not part of this build" else "Purchase verification is not available",
    )

    private fun VerificationOutcome.toFlowState(productId: String): PurchaseFlowState = when (this) {
        is VerificationOutcome.Granted -> PurchaseFlowState.Completed(productId, entitlements)
        VerificationOutcome.Pending -> PurchaseFlowState.AwaitingPayment(productId)
        VerificationOutcome.OwnedByOtherAccount -> PurchaseFlowState.OwnedByOtherAccount(productId)
        VerificationOutcome.Rejected -> PurchaseFlowState.Rejected(productId)
        is VerificationOutcome.Unreachable -> PurchaseFlowState.Processing(productId)
    }
}
