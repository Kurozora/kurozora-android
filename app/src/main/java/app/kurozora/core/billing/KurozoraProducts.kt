package app.kurozora.core.billing

/** The backend entitlement a product grants (`store_products.entitlements`). */
enum class KurozoraEntitlement { PLUS, PRO }

/** Kurozora+ base plans of the single `app.kurozora.kplus` subscription (docs/play-billing-plan.md §5). */
enum class PlusPlan(val basePlanId: String, val months: Int) {
    MONTHLY("monthly", 1),
    SIX_MONTHS("six-months", 6),
    YEARLY("yearly", 12),
    ;

    companion object {
        fun fromBasePlanId(id: String?): PlusPlan? = entries.firstOrNull { it.basePlanId == id }
    }
}

/** Tip Jar consumables, cheapest first. Every tip grants Pro. */
enum class TipTier(val productId: String) {
    WOLF("app.kurozora.consumable.wolf_tip"),
    TIGER("app.kurozora.consumable.tiger_tip"),
    DEMON("app.kurozora.consumable.demon_tip"),
    DRAGON("app.kurozora.consumable.dragon_tip"),
    GOD("app.kurozora.consumable.god_tip"),
    EXTRATERRESTRIAL("app.kurozora.consumable.extraterrestrial_tip"),
    ETERNAL("app.kurozora.consumable.eternal_tip"),
    ;

    companion object {
        fun fromProductId(id: String): TipTier? = entries.firstOrNull { it.productId == id }
    }
}

object KurozoraProducts {
    const val PLUS_SUBSCRIPTION_ID = "app.kurozora.kplus"

    val subscriptionIds: List<String> = listOf(PLUS_SUBSCRIPTION_ID)
    val oneTimeIds: List<String> = TipTier.entries.map { it.productId }

    fun entitlementFor(productId: String): KurozoraEntitlement? = when {
        productId == PLUS_SUBSCRIPTION_ID -> KurozoraEntitlement.PLUS
        TipTier.fromProductId(productId) != null -> KurozoraEntitlement.PRO
        else -> null
    }

    /**
     * The offer to sell for [plan]: a free-trial offer when Play says the user is eligible
     * (Play only returns eligible offers), otherwise the plain base plan.
     */
    fun offerFor(catalog: BillingCatalog, plan: PlusPlan): BillingOffer? {
        val offers = catalog.product(PLUS_SUBSCRIPTION_ID)?.offers
            ?.filter { it.basePlanId == plan.basePlanId }
            .orEmpty()
        return offers.firstOrNull { it.offerId != null && it.freeTrialPhase != null }
            ?: offers.firstOrNull { it.offerId == null }
            ?: offers.firstOrNull()
    }

    fun offerFor(catalog: BillingCatalog, tip: TipTier): BillingOffer? =
        catalog.product(tip.productId)?.offers?.firstOrNull()

    /**
     * Whole-percent saving of [plan] against paying monthly for the same time, or null when
     * there is no saving or prices are missing. Uses micros, so currency and rounding are Play's.
     */
    fun savingsPercent(catalog: BillingCatalog, plan: PlusPlan): Int? {
        if (plan == PlusPlan.MONTHLY) return null
        val monthly = offerFor(catalog, PlusPlan.MONTHLY)?.recurringPhase ?: return null
        val target = offerFor(catalog, plan)?.recurringPhase ?: return null
        if (monthly.currencyCode != target.currencyCode || monthly.priceAmountMicros <= 0) return null
        val fullPrice = monthly.priceAmountMicros * plan.months
        if (target.priceAmountMicros >= fullPrice) return null
        return (((fullPrice - target.priceAmountMicros) * 100) / fullPrice).toInt()
    }

    /** How to move from [current] to [target] (docs/play-billing-plan.md §6.1 step 4). */
    fun replacementModeFor(current: PlusPlan, target: PlusPlan): SubscriptionReplacementMode =
        if (target.months > current.months) {
            SubscriptionReplacementMode.CHARGE_PRORATED_PRICE
        } else {
            SubscriptionReplacementMode.DEFERRED
        }
}

/** A parsed ISO-8601 billing period such as `P1W`, `P6M` or `P1Y`. */
data class BillingPeriod(val count: Int, val unit: Unit) {
    enum class Unit { DAY, WEEK, MONTH, YEAR }

    companion object {
        private val pattern = Regex("""^P(\d+)([DWMY])$""")

        fun parse(value: String): BillingPeriod? {
            val match = pattern.matchEntire(value.trim().uppercase()) ?: return null
            val count = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val unit = when (match.groupValues[2]) {
                "D" -> Unit.DAY
                "W" -> Unit.WEEK
                "M" -> Unit.MONTH
                else -> Unit.YEAR
            }
            return BillingPeriod(count, unit)
        }
    }
}
