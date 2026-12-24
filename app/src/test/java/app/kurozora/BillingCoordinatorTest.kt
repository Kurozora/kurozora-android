package app.kurozora

import app.kurozora.core.billing.BillingAccount
import app.kurozora.core.billing.BillingCoordinator
import app.kurozora.core.billing.BillingErrorCode
import app.kurozora.core.billing.BillingProductType
import app.kurozora.core.billing.BillingPurchase
import app.kurozora.core.billing.BillingPurchaseState
import app.kurozora.core.billing.FakeBillingGateway
import app.kurozora.core.billing.FakePurchaseVerifier
import app.kurozora.core.billing.KurozoraEntitlement
import app.kurozora.core.billing.KurozoraProducts
import app.kurozora.core.billing.PendingPurchaseRecord
import app.kurozora.core.billing.PendingPurchaseStore
import app.kurozora.core.billing.PlusPlan
import app.kurozora.core.billing.PurchaseFlowState
import app.kurozora.core.billing.SyncReason
import app.kurozora.core.billing.TipTier
import app.kurozora.core.billing.UnavailablePurchaseVerifier
import app.kurozora.core.billing.VerificationOutcome
import app.kurozora.core.billing.VerificationScheduler
import app.kurozora.core.settings.InMemoryKeyValueStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Purchase → backend verification → entitlement flow (docs/play-billing-plan.md, phase 2). */
@OptIn(ExperimentalCoroutinesApi::class)
class BillingCoordinatorTest {

    private val userA = BillingAccount(accountId = "1", userUuid = "uuid-a")
    private val userB = BillingAccount(accountId = "2", userUuid = "uuid-b")
    private val catalog = FakeBillingGateway.defaultCatalog()
    private val tip = KurozoraProducts.offerFor(catalog, TipTier.WOLF)!!
    private val monthly = KurozoraProducts.offerFor(catalog, PlusPlan.MONTHLY)!!

    private class RecordingScheduler : VerificationScheduler {
        var scheduled = 0
        var cancelled = 0
        override fun schedule() { scheduled++ }
        override fun cancel() { cancelled++ }
    }

    private inner class Harness(scope: TestScope, initial: BillingAccount? = userA, verifierAvailable: Boolean = true) {
        val gateway = FakeBillingGateway()
        val verifier = FakePurchaseVerifier(gateway, isAvailable = verifierAvailable)
        val store = PendingPurchaseStore(InMemoryKeyValueStore())
        val scheduler = RecordingScheduler()
        val accounts = MutableStateFlow(initial)
        var entitlementRefreshes = 0
        val coordinator = BillingCoordinator(
            gateway = gateway,
            verifier = verifier,
            pendingStore = store,
            scheduler = scheduler,
            accounts = accounts,
            scope = scope.backgroundScope,
        )

        init {
            scope.backgroundScope.launch { coordinator.entitlementsChanged.collect { entitlementRefreshes++ } }
        }

        val purchase get() = coordinator.state.value.purchase
    }

    private fun ownedPurchase(token: String, uuid: String?, type: BillingProductType = BillingProductType.ONE_TIME) =
        BillingPurchase(
            purchaseToken = token,
            productIds = listOf(if (type == BillingProductType.ONE_TIME) TipTier.GOD.productId else KurozoraProducts.PLUS_SUBSCRIPTION_ID),
            productType = type,
            state = BillingPurchaseState.PURCHASED,
            isAcknowledged = false,
            isAutoRenewing = type == BillingProductType.SUBSCRIPTION,
            isSuspended = false,
            obfuscatedAccountId = uuid,
            orderId = "GPA.$token",
            purchaseTimeMillis = 0,
        )

    @Test
    fun purchaseIsVerifiedByTheBackendBeforeAnythingIsGranted() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)

        assertNull(h.coordinator.purchase(null, tip))

        assertEquals(PurchaseFlowState.Completed(tip.productId, setOf(KurozoraEntitlement.PRO)), h.purchase)
        assertEquals(1, h.verifier.requests.size)
        assertEquals("uuid-a", h.gateway.launchedRequests.single().obfuscatedAccountId)
        assertEquals(1, h.entitlementRefreshes)
        assertTrue("Nothing left to retry", h.store.load(userA.accountId).isEmpty())
        assertEquals(0, h.scheduler.scheduled)
    }

    @Test
    fun pendingPaymentGrantsNothingUntilGoogleCompletesIt() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.gateway.nextScenario = FakeBillingGateway.Scenario.PENDING

        h.coordinator.purchase(null, monthly)

        assertEquals(PurchaseFlowState.AwaitingPayment(monthly.productId), h.purchase)
        assertTrue(h.verifier.requests.isEmpty())
        assertEquals(0, h.entitlementRefreshes)
        assertEquals(setOf(monthly.productId), h.coordinator.state.value.pendingProductIds)

        h.gateway.completePending(h.gateway.owned.single().purchaseToken)

        assertTrue(h.purchase is PurchaseFlowState.Completed)
        assertEquals(1, h.entitlementRefreshes)
        assertTrue(h.coordinator.state.value.pendingProductIds.isEmpty())
    }

    @Test
    fun unreachableBackendIsHonestAndRetriedInTheBackground() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.verifier.scriptedOutcome = VerificationOutcome.Unreachable("offline")

        h.coordinator.purchase(null, tip)

        assertEquals(PurchaseFlowState.Processing(tip.productId), h.purchase)
        assertEquals(0, h.entitlementRefreshes)
        assertEquals(1, h.scheduler.scheduled)
        assertEquals(
            PendingPurchaseRecord.State.AWAITING_VERIFICATION,
            h.store.load(userA.accountId).single().state,
        )

        // The worker runs once the backend is back.
        h.verifier.scriptedOutcome = null
        val summary = h.coordinator.sync(SyncReason.BACKGROUND)

        assertEquals(1, summary.granted)
        assertFalse(summary.needsRetry)
        assertEquals(1, h.entitlementRefreshes)
        assertTrue(h.store.load(userA.accountId).isEmpty())
    }

    @Test
    fun grantedButNotAcknowledgedIsSentAgain() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.verifier.scriptedOutcome = VerificationOutcome.Granted(setOf(KurozoraEntitlement.PLUS), processed = false)

        h.coordinator.purchase(null, monthly)

        assertTrue(h.purchase is PurchaseFlowState.Completed)
        assertEquals(1, h.scheduler.scheduled)
        val summary = h.coordinator.sync(SyncReason.BACKGROUND)
        assertTrue(summary.needsRetry)
        assertEquals(1, h.store.load(userA.accountId).size)
    }

    @Test
    fun anotherAccountsPurchaseIsNeverClaimed() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.gateway.owned += ownedPurchase("token-b", uuid = "uuid-b")

        val summary = h.coordinator.sync(SyncReason.USER_REQUESTED)

        assertEquals(1, summary.ownedByOtherAccount)
        assertTrue(h.verifier.requests.isEmpty())
        assertEquals(0, h.entitlementRefreshes)
    }

    @Test
    fun switchingAccountsSyncsTheNewAccountsPurchases() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.gateway.owned += ownedPurchase("token-b", uuid = "uuid-b", type = BillingProductType.SUBSCRIPTION)
        assertTrue(h.verifier.requests.isEmpty())

        h.accounts.value = userB

        assertEquals(listOf("token-b"), h.verifier.requests.map { it.purchaseToken })
        assertEquals(BillingProductType.SUBSCRIPTION, h.verifier.requests.single().productType)
        assertEquals(1, h.entitlementRefreshes)
    }

    @Test
    fun appKilledMidPurchaseIsRecoveredByTheNextSync() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this, initial = null)
        // Paid in Play, but the app died before the purchase callback arrived.
        h.gateway.owned += ownedPurchase("token-a", uuid = "uuid-a")

        h.accounts.value = userA

        assertEquals(1, h.verifier.requests.size)
        assertTrue(h.gateway.owned.isEmpty())
        assertEquals(1, h.entitlementRefreshes)
    }

    @Test
    fun rejectedPurchaseIsForgotten() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.verifier.scriptedOutcome = VerificationOutcome.Rejected

        h.coordinator.purchase(null, tip)

        assertEquals(PurchaseFlowState.Rejected(tip.productId), h.purchase)
        assertTrue(h.store.load(userA.accountId).isEmpty())
        assertEquals(0, h.entitlementRefreshes)
    }

    @Test
    fun alreadyOwnedStartsASync() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.gateway.owned += ownedPurchase("token-sub", uuid = "uuid-a", type = BillingProductType.SUBSCRIPTION)
        h.verifier.scriptedOutcome = VerificationOutcome.Unreachable("down") // Keep the account sync from finishing it.
        h.coordinator.sync(SyncReason.USER_REQUESTED)
        h.verifier.scriptedOutcome = null
        h.verifier.requests.clear()
        h.gateway.nextScenario = FakeBillingGateway.Scenario.ALREADY_OWNED

        h.coordinator.purchase(null, monthly)

        assertEquals(BillingErrorCode.ITEM_ALREADY_OWNED, (h.purchase as PurchaseFlowState.Failed).error.code)
        assertEquals(listOf("token-sub"), h.verifier.requests.map { it.purchaseToken })
    }

    @Test
    fun cancelReturnsToIdle() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        h.gateway.nextScenario = FakeBillingGateway.Scenario.CANCEL

        h.coordinator.purchase(null, tip)

        assertEquals(PurchaseFlowState.Idle, h.purchase)
    }

    @Test
    fun nothingIsSoldWithoutAServerThatCanVerify() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this, verifierAvailable = false)

        h.coordinator.loadCatalog()
        val error = h.coordinator.purchase(null, tip)

        assertEquals(false, h.coordinator.state.value.isAvailable)
        assertEquals(BillingErrorCode.BILLING_UNAVAILABLE, error!!.code)
        assertTrue(h.gateway.launchedRequests.isEmpty())
        assertTrue(h.coordinator.sync(SyncReason.USER_REQUESTED).skipped)
    }

    @Test
    fun liveVerifierPlaceholderIsUnavailable() = runTest {
        val verifier = UnavailablePurchaseVerifier()
        assertFalse(verifier.isAvailable)
    }

    @Test
    fun signingOutStopsBackgroundRetriesAndBlocksPurchases() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)
        val cancelledBefore = h.scheduler.cancelled

        h.accounts.value = null

        assertEquals(cancelledBefore + 1, h.scheduler.cancelled)
        assertEquals(BillingErrorCode.DEVELOPER_ERROR, h.coordinator.purchase(null, tip)!!.code)
        assertTrue(h.coordinator.sync(SyncReason.USER_REQUESTED).skipped)
    }

    @Test
    fun catalogComesFromTheStore() = runTest(UnconfinedTestDispatcher()) {
        val h = Harness(this)

        h.coordinator.loadCatalog()

        val state = h.coordinator.state.value
        assertEquals(true, state.isAvailable)
        assertFalse(state.isCatalogLoading)
        assertEquals("$3.99", KurozoraProducts.offerFor(state.catalog!!, PlusPlan.MONTHLY)!!.recurringPhase!!.formattedPrice)
        assertTrue(state.catalog!!.unavailableProductIds.isEmpty())
    }

    @Test
    fun pendingStoreIsPerAccountKeepsFirstSeenAndExpires() {
        var now = 1_000L
        val kv = InMemoryKeyValueStore()
        val store = PendingPurchaseStore(kv) { now }

        store.upsert("1", "t1", TipTier.WOLF.productId, BillingProductType.ONE_TIME, PendingPurchaseRecord.State.AWAITING_PAYMENT)
        now += 500
        store.upsert("1", "t1", TipTier.WOLF.productId, BillingProductType.ONE_TIME, PendingPurchaseRecord.State.AWAITING_VERIFICATION)

        val record = store.load("1").single()
        assertEquals(1_000L, record.firstSeenMillis)
        assertEquals(PendingPurchaseRecord.State.AWAITING_VERIFICATION, record.state)
        assertTrue("Other accounts see nothing", store.load("2").isEmpty())

        now += PendingPurchaseStore.MAX_AGE_MILLIS + 1
        assertTrue(store.load("1").isEmpty())
        assertNull(kv.getStringOrNull(PendingPurchaseStore.KEY_PREFIX + "1"))

        kv.putString(PendingPurchaseStore.KEY_PREFIX + "3", "not json")
        assertTrue("Corrupt data is dropped, not crashed on", store.load("3").isEmpty())
    }
}
