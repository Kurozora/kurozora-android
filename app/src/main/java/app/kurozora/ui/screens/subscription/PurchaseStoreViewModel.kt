package app.kurozora.ui.screens.subscription

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.billing.BillingCatalog
import app.kurozora.core.billing.BillingCoordinator
import app.kurozora.core.billing.BillingOffer
import app.kurozora.core.billing.BillingPeriod
import app.kurozora.core.billing.BillingState
import app.kurozora.core.billing.KurozoraProducts
import app.kurozora.core.billing.PlusPlan
import app.kurozora.core.billing.SyncReason
import app.kurozora.core.billing.SyncSummary
import app.kurozora.core.billing.TipTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Shared by the Kurozora+ and Tip Jar screens: prices from Play, purchase and "Sync Purchases". */
class PurchaseStoreViewModel(
    private val coordinator: BillingCoordinator,
) : ViewModel() {

    val state: StateFlow<BillingState> = coordinator.state

    private val _syncResult = MutableStateFlow<SyncSummary?>(null)
    val syncResult: StateFlow<SyncSummary?> = _syncResult.asStateFlow()

    /** Prices are read fresh every time a purchase screen opens (plan §6.1 step 2). */
    fun loadCatalog() {
        viewModelScope.launch { coordinator.loadCatalog() }
    }

    fun buy(activity: Activity?, offer: BillingOffer) {
        coordinator.purchase(activity, offer)
    }

    fun syncPurchases() {
        viewModelScope.launch { _syncResult.value = coordinator.sync(SyncReason.USER_REQUESTED) }
    }

    fun dismissPurchaseResult() = coordinator.dismissPurchaseResult()

    fun dismissSyncResult() {
        _syncResult.value = null
    }

    fun showPaymentIssueMessages(activity: Activity?) = coordinator.showPaymentIssueMessages(activity)
}

/** What the Kurozora+ screen can offer this user. */
enum class PlusPurchaseStatus {
    /** Paid through Google Play on this account: show "Manage in Google Play". */
    ACTIVE_ON_PLAY,

    /** Subscribed through the App Store or kurozora.app; selling here would charge twice. */
    ACTIVE_ELSEWHERE,

    /** F-Droid build, no Play Store, or the backend cannot verify Play purchases yet. */
    UNAVAILABLE,
    SIGN_IN_REQUIRED,

    /** This Google account already pays for Kurozora+ on another Kurozora account. */
    OWNED_BY_OTHER_ACCOUNT,
    CAN_BUY,
}

internal fun plusPurchaseStatus(state: BillingState, isAuthenticated: Boolean, isSubscribed: Boolean): PlusPurchaseStatus = when {
    isAuthenticated && state.activeSubscription != null -> PlusPurchaseStatus.ACTIVE_ON_PLAY
    isAuthenticated && isSubscribed -> PlusPurchaseStatus.ACTIVE_ELSEWHERE
    state.isAvailable == false -> PlusPurchaseStatus.UNAVAILABLE
    !isAuthenticated -> PlusPurchaseStatus.SIGN_IN_REQUIRED
    state.subscriptionOwnedByOtherAccount -> PlusPurchaseStatus.OWNED_BY_OTHER_ACCOUNT
    else -> PlusPurchaseStatus.CAN_BUY
}

/** Whether tips can be bought: they are consumable, so owning Pro never blocks another one. */
internal fun canBuyTips(state: BillingState, isAuthenticated: Boolean): Boolean =
    isAuthenticated && state.isAvailable != false

/** Display data for one Kurozora+ row, all from Play's catalog in the user's currency. */
data class PlusPlanPricing(
    val plan: PlusPlan,
    val offer: BillingOffer?,
    val price: String?,
    val freeTrial: BillingPeriod?,
    val monthlyPrice: String?,
    val savingsPercent: Int?,
)

internal fun plusPlanPricing(catalog: BillingCatalog?, plan: PlusPlan, locale: Locale): PlusPlanPricing {
    val offer = catalog?.let { KurozoraProducts.offerFor(it, plan) }
    val recurring = offer?.recurringPhase
    val monthly = recurring?.takeIf { plan.months > 1 }?.let {
        formatMicros(it.priceAmountMicros / plan.months, it.currencyCode, locale)
    }
    return PlusPlanPricing(
        plan = plan,
        offer = offer,
        price = recurring?.formattedPrice,
        freeTrial = offer?.freeTrialPhase?.let { BillingPeriod.parse(it.billingPeriod) },
        monthlyPrice = monthly,
        savingsPercent = catalog?.let { KurozoraProducts.savingsPercent(it, plan) },
    )
}

internal fun tipPrice(catalog: BillingCatalog?, tier: TipTier): Pair<BillingOffer, String>? {
    val offer = catalog?.let { KurozoraProducts.offerFor(it, tier) } ?: return null
    val price = offer.pricePhases.firstOrNull()?.formattedPrice ?: return null
    return offer to price
}

/** Formats a micros amount in [currencyCode]; null when the currency is unknown to the JVM. */
internal fun formatMicros(micros: Long, currencyCode: String, locale: Locale): String? = runCatching {
    NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(currencyCode)
    }.format(micros / 1_000_000.0)
}.getOrNull()

/** Play's subscription center, opened on Kurozora+ (plan §6.4). */
internal fun playSubscriptionsUrl(packageName: String): String =
    "https://play.google.com/store/account/subscriptions?sku=${KurozoraProducts.PLUS_SUBSCRIPTION_ID}&package=$packageName"
