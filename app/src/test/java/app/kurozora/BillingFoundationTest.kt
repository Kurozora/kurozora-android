package app.kurozora

import app.kurozora.core.billing.BillingCatalog
import app.kurozora.core.billing.BillingError
import app.kurozora.core.billing.BillingErrorCode
import app.kurozora.core.billing.BillingPeriod
import app.kurozora.core.billing.BillingProductType
import app.kurozora.core.billing.BillingPurchaseState
import app.kurozora.core.billing.BillingResult
import app.kurozora.core.billing.FakeBillingGateway
import app.kurozora.core.billing.KurozoraEntitlement
import app.kurozora.core.billing.KurozoraProducts
import app.kurozora.core.billing.NoOpBillingGateway
import app.kurozora.core.billing.PlusPlan
import app.kurozora.core.billing.PurchaseRequest
import app.kurozora.core.billing.PurchaseUpdate
import app.kurozora.core.billing.SubscriptionReplacement
import app.kurozora.core.billing.SubscriptionReplacementMode
import app.kurozora.core.billing.TipTier
import app.kurozora.core.billing.messageRes
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Store-agnostic billing pieces (docs/play-billing-plan.md, phase 1). Runs for both flavors. */
class BillingFoundationTest {

    private val catalog = FakeBillingGateway.defaultCatalog()
    private val userUuid = "6f1c2a52-3a8f-4b8e-9d2b-6c7e0b1f2a3d"

    @Test
    fun productsMapToBackendEntitlements() {
        assertEquals(KurozoraEntitlement.PLUS, KurozoraProducts.entitlementFor(KurozoraProducts.PLUS_SUBSCRIPTION_ID))
        TipTier.entries.forEach { assertEquals(KurozoraEntitlement.PRO, KurozoraProducts.entitlementFor(it.productId)) }
        assertNull("Kurozora One is not sold on Android", KurozoraProducts.entitlementFor("app.kurozora.nonConsumable.kurozoraOne"))
        assertEquals(7, KurozoraProducts.oneTimeIds.size)
    }

    @Test
    fun eligibleFreeTrialIsPreferredOverThePlainBasePlan() {
        PlusPlan.entries.forEach { plan ->
            val offer = KurozoraProducts.offerFor(catalog, plan)
            assertNotNull(offer)
            assertEquals(plan.basePlanId, offer!!.basePlanId)
            assertNotNull("${plan.name} should sell its trial", offer.freeTrialPhase)
        }
        assertEquals("P1W", KurozoraProducts.offerFor(catalog, PlusPlan.MONTHLY)!!.freeTrialPhase!!.billingPeriod)

        // Play leaves out offers the user is not eligible for (e.g. they already had a trial).
        val noTrials = BillingCatalog(
            catalog.products.map { product -> product.copy(offers = product.offers.filter { it.offerId == null }) }
        )
        val offer = KurozoraProducts.offerFor(noTrials, PlusPlan.YEARLY)!!
        assertNull(offer.offerId)
        assertNull(offer.freeTrialPhase)
        assertEquals("$17.99", offer.recurringPhase!!.formattedPrice)
    }

    @Test
    fun savingsAreComputedFromMicrosAgainstMonthly() {
        assertNull(KurozoraProducts.savingsPercent(catalog, PlusPlan.MONTHLY))
        assertEquals(54, KurozoraProducts.savingsPercent(catalog, PlusPlan.SIX_MONTHS)) // 10.99 vs 6 × 3.99
        assertEquals(62, KurozoraProducts.savingsPercent(catalog, PlusPlan.YEARLY)) // 17.99 vs 12 × 3.99
        assertNull(KurozoraProducts.savingsPercent(BillingCatalog(emptyList()), PlusPlan.YEARLY))
    }

    @Test
    fun upgradesProrateAndDowngradesWaitForRenewal() {
        assertEquals(SubscriptionReplacementMode.CHARGE_PRORATED_PRICE, KurozoraProducts.replacementModeFor(PlusPlan.MONTHLY, PlusPlan.YEARLY))
        assertEquals(SubscriptionReplacementMode.DEFERRED, KurozoraProducts.replacementModeFor(PlusPlan.YEARLY, PlusPlan.SIX_MONTHS))
    }

    @Test
    fun billingPeriodsParse() {
        assertEquals(BillingPeriod(1, BillingPeriod.Unit.WEEK), BillingPeriod.parse("P1W"))
        assertEquals(BillingPeriod(6, BillingPeriod.Unit.MONTH), BillingPeriod.parse("P6M"))
        assertEquals(BillingPeriod(1, BillingPeriod.Unit.YEAR), BillingPeriod.parse(" p1y "))
        assertNull(BillingPeriod.parse(""))
        assertNull(BillingPeriod.parse("P0M"))
        assertNull(BillingPeriod.parse("1M"))
    }

    @Test
    fun fakePurchaseCarriesTheAccountAndWaitsForTheServer() = runBlocking {
        val gateway = FakeBillingGateway()
        val offer = KurozoraProducts.offerFor(catalog, TipTier.DRAGON)!!

        val update = async { gateway.purchaseUpdates.first() }
        yield()
        assertNull(gateway.launchPurchase(null, PurchaseRequest(offer, userUuid)))
        val purchase = (update.await() as PurchaseUpdate.Purchases).purchases.single()

        assertEquals(BillingPurchaseState.PURCHASED, purchase.state)
        assertTrue(purchase.belongsTo(userUuid))
        assertFalse(purchase.belongsTo("someone-else"))
        assertTrue("Backend must verify and consume it", purchase.needsServerProcessing)

        gateway.markProcessedByServer(purchase.purchaseToken)
        val owned = gateway.queryOwnedPurchases(BillingProductType.ONE_TIME) as BillingResult.Success
        assertTrue("A consumed tip can be bought again", owned.value.isEmpty())
    }

    @Test
    fun pendingPurchaseGrantsNothingUntilPlayCompletesIt() = runBlocking {
        val gateway = FakeBillingGateway().apply { nextScenario = FakeBillingGateway.Scenario.PENDING }
        val offer = KurozoraProducts.offerFor(catalog, PlusPlan.MONTHLY)!!

        val first = async { gateway.purchaseUpdates.first() }
        yield()
        gateway.launchPurchase(null, PurchaseRequest(offer, userUuid))
        val pending = (first.await() as PurchaseUpdate.Purchases).purchases.single()
        assertEquals(BillingPurchaseState.PENDING, pending.state)
        assertFalse(pending.needsServerProcessing)

        val second = async { gateway.purchaseUpdates.first() }
        yield()
        gateway.completePending(pending.purchaseToken)
        val completed = (second.await() as PurchaseUpdate.Purchases).purchases.single()
        assertEquals(BillingPurchaseState.PURCHASED, completed.state)
        assertTrue(completed.needsServerProcessing)
    }

    @Test
    fun planChangeReplacesTheOldSubscription() = runBlocking {
        val gateway = FakeBillingGateway()
        gateway.launchPurchase(null, PurchaseRequest(KurozoraProducts.offerFor(catalog, PlusPlan.MONTHLY)!!, userUuid))
        val monthly = (gateway.queryOwnedPurchases(BillingProductType.SUBSCRIPTION) as BillingResult.Success).value.single()

        gateway.launchPurchase(
            null,
            PurchaseRequest(
                offer = KurozoraProducts.offerFor(catalog, PlusPlan.YEARLY)!!,
                obfuscatedAccountId = userUuid,
                replacement = SubscriptionReplacement(
                    oldProductId = KurozoraProducts.PLUS_SUBSCRIPTION_ID,
                    oldPurchaseToken = monthly.purchaseToken,
                    mode = KurozoraProducts.replacementModeFor(PlusPlan.MONTHLY, PlusPlan.YEARLY),
                ),
            ),
        )
        val subs = (gateway.queryOwnedPurchases(BillingProductType.SUBSCRIPTION) as BillingResult.Success).value
        assertEquals(1, subs.size)
        assertNotEquals(monthly.purchaseToken, subs.single().purchaseToken)
        assertEquals(SubscriptionReplacementMode.CHARGE_PRORATED_PRICE, gateway.launchedRequests.last().replacement!!.mode)
    }

    @Test
    fun fdroidBuildReportsPurchasesAsUnavailable() = runBlocking {
        val gateway = NoOpBillingGateway()
        assertFalse(gateway.isSupported)
        val connected = gateway.connect() as BillingResult.Failure
        assertEquals(BillingErrorCode.BILLING_UNAVAILABLE, connected.error.code)
        val offer = KurozoraProducts.offerFor(catalog, TipTier.WOLF)!!
        assertEquals(BillingErrorCode.BILLING_UNAVAILABLE, gateway.launchPurchase(null, PurchaseRequest(offer, userUuid)).code)
    }

    @Test
    fun everyBillingErrorHasAUserMessage() {
        val strings = app.kurozora.test.ResourceStrings.English
        BillingErrorCode.entries.forEach { code ->
            val text = strings(BillingError(code, debugMessage = "internal detail").messageRes())
            assertTrue("$code has no message", text.isNotBlank())
            assertFalse("Debug text must never reach users", text.contains("internal detail"))
        }
        assertTrue(BillingError(BillingErrorCode.NETWORK_ERROR).isRetryable)
        assertFalse(BillingError(BillingErrorCode.PAYMENT_DECLINED).isRetryable)
    }

    @Test
    fun sharedAndFossCodeNeverImportsPlayBilling() {
        val offenders = listOf("src/main/java", "src/foss/java").flatMap { root ->
            File(root).walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filter { file -> file.readLines().any { it.trimStart().startsWith("import com.android.billingclient") } }
                .map { it.path }
                .toList()
        }
        assertTrue("Play Billing may only be used under src/play: $offenders", offenders.isEmpty())
    }
}
