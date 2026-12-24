package app.kurozora

import app.kurozora.core.billing.BillingPeriod
import app.kurozora.core.billing.BillingProductType
import app.kurozora.core.billing.BillingPurchase
import app.kurozora.core.billing.BillingPurchaseState
import app.kurozora.core.billing.BillingState
import app.kurozora.core.billing.FakeBillingGateway
import app.kurozora.core.billing.KurozoraProducts
import app.kurozora.core.billing.PlusPlan
import app.kurozora.core.billing.TipTier
import app.kurozora.ui.screens.subscription.PlusPurchaseStatus
import app.kurozora.ui.screens.subscription.canBuyTips
import app.kurozora.ui.screens.subscription.formatMicros
import app.kurozora.ui.screens.subscription.playSubscriptionsUrl
import app.kurozora.ui.screens.subscription.plusPlanPricing
import app.kurozora.ui.screens.subscription.plusPurchaseStatus
import app.kurozora.ui.screens.subscription.tipPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** What the Kurozora+ and Tip Jar screens show for each billing state (docs/play-billing-plan.md §6.4). */
class PurchaseScreenLogicTest {

    private val catalog = FakeBillingGateway.defaultCatalog()
    private val ready = BillingState(isAvailable = true, catalog = catalog)
    private val playSubscription = BillingPurchase(
        purchaseToken = "t",
        productIds = listOf(KurozoraProducts.PLUS_SUBSCRIPTION_ID),
        productType = BillingProductType.SUBSCRIPTION,
        state = BillingPurchaseState.PURCHASED,
        isAcknowledged = true,
        isAutoRenewing = true,
        isSuspended = false,
        obfuscatedAccountId = "uuid",
        orderId = null,
        purchaseTimeMillis = 0,
    )

    @Test
    fun plusStatusCoversEveryCase() {
        assertEquals(PlusPurchaseStatus.CAN_BUY, plusPurchaseStatus(ready, isAuthenticated = true, isSubscribed = false))
        assertEquals(PlusPurchaseStatus.SIGN_IN_REQUIRED, plusPurchaseStatus(ready, isAuthenticated = false, isSubscribed = false))
        assertEquals(
            PlusPurchaseStatus.UNAVAILABLE,
            plusPurchaseStatus(BillingState(isAvailable = false), isAuthenticated = true, isSubscribed = false),
        )
        assertEquals(
            PlusPurchaseStatus.ACTIVE_ON_PLAY,
            plusPurchaseStatus(ready.copy(activeSubscription = playSubscription), isAuthenticated = true, isSubscribed = true),
        )
        assertEquals(
            PlusPurchaseStatus.OWNED_BY_OTHER_ACCOUNT,
            plusPurchaseStatus(ready.copy(subscriptionOwnedByOtherAccount = true), isAuthenticated = true, isSubscribed = false),
        )
    }

    @Test
    fun anAppleOrWebSubscriptionBlocksBuyingAgain() {
        // No Play subscription for this account, yet the backend says Kurozora+ is active.
        assertEquals(PlusPurchaseStatus.ACTIVE_ELSEWHERE, plusPurchaseStatus(ready, isAuthenticated = true, isSubscribed = true))
        // Also in the F-Droid build: the subscription still shows as active.
        assertEquals(
            PlusPurchaseStatus.ACTIVE_ELSEWHERE,
            plusPurchaseStatus(BillingState(isAvailable = false), isAuthenticated = true, isSubscribed = true),
        )
    }

    @Test
    fun tipsCanBeBoughtAgainEvenWithPro() {
        assertTrue(canBuyTips(ready, isAuthenticated = true))
        assertFalse(canBuyTips(ready, isAuthenticated = false))
        assertFalse(canBuyTips(BillingState(isAvailable = false), isAuthenticated = true))
    }

    @Test
    fun plusPricingComesFromTheCatalog() {
        val monthly = plusPlanPricing(catalog, PlusPlan.MONTHLY, Locale.US)
        assertEquals("$3.99", monthly.price)
        assertEquals(BillingPeriod(1, BillingPeriod.Unit.WEEK), monthly.freeTrial)
        assertNull("No per-month line for the monthly plan", monthly.monthlyPrice)
        assertNull(monthly.savingsPercent)

        val yearly = plusPlanPricing(catalog, PlusPlan.YEARLY, Locale.US)
        assertEquals("$17.99", yearly.price)
        assertEquals("$1.50", yearly.monthlyPrice)
        assertEquals(62, yearly.savingsPercent)
        assertEquals(BillingPeriod(2, BillingPeriod.Unit.WEEK), yearly.freeTrial)

        val missing = plusPlanPricing(null, PlusPlan.SIX_MONTHS, Locale.US)
        assertNull(missing.offer)
        assertNull(missing.price)
    }

    @Test
    fun tipPricesComeFromTheCatalog() {
        assertEquals("$0.99", tipPrice(catalog, TipTier.WOLF)!!.second)
        assertEquals("$99.99", tipPrice(catalog, TipTier.ETERNAL)!!.second)
        assertNull(tipPrice(null, TipTier.WOLF))
    }

    @Test
    fun currencyFormattingFollowsTheLocale() {
        assertEquals("$1.50", formatMicros(1_500_000, "USD", Locale.US))
        assertTrue(formatMicros(1_500_000, "TRY", Locale.forLanguageTag("tr-TR"))!!.contains("1,50"))
        assertNull(formatMicros(1_500_000, "NOT_A_CURRENCY", Locale.US))
    }

    @Test
    fun manageLinkOpensPlaySubscriptionCenterForKurozoraPlus() {
        assertEquals(
            "https://play.google.com/store/account/subscriptions?sku=app.kurozora.kplus&package=app.kurozora.android",
            playSubscriptionsUrl("app.kurozora.android"),
        )
    }
}
