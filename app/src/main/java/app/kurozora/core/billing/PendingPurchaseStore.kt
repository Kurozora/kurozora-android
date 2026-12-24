package app.kurozora.core.billing

import app.kurozora.core.settings.KeyValueStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A store purchase the backend has not finished with yet, remembered across restarts. */
@Serializable
data class PendingPurchaseRecord(
    val purchaseToken: String,
    val productId: String,
    val productType: BillingProductType,
    val state: State,
    val firstSeenMillis: Long,
) {
    @Serializable
    enum class State {
        /** Google is waiting for the payment (family approval, cash). */
        AWAITING_PAYMENT,

        /** Paid, but the backend has not confirmed it (offline, 5xx, or not yet acknowledged). */
        AWAITING_VERIFICATION,
    }
}

/**
 * Per-account list of [PendingPurchaseRecord]s in `kurozora_prefs.xml`, which backup and device
 * transfer already exclude. Google Play stays the source of truth: [BillingCoordinator] drops a
 * record once Play no longer reports its token. Only tokens and product IDs are kept, no payment data.
 */
class PendingPurchaseStore(
    private val store: KeyValueStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(PendingPurchaseRecord.serializer())

    fun load(accountId: String): List<PendingPurchaseRecord> {
        val raw = store.getStringOrNull(key(accountId)) ?: return emptyList()
        val records = runCatching { json.decodeFromString(serializer, raw) }.getOrElse {
            store.remove(key(accountId))
            return emptyList()
        }
        val fresh = records.filter { clock() - it.firstSeenMillis <= MAX_AGE_MILLIS }
        if (fresh.size != records.size) save(accountId, fresh)
        return fresh
    }

    /** Adds the purchase, or updates its state while keeping when it was first seen. */
    fun upsert(
        accountId: String,
        purchaseToken: String,
        productId: String,
        productType: BillingProductType,
        state: PendingPurchaseRecord.State,
    ) {
        val records = load(accountId)
        val existing = records.firstOrNull { it.purchaseToken == purchaseToken }
        val record = PendingPurchaseRecord(
            purchaseToken = purchaseToken,
            productId = productId,
            productType = productType,
            state = state,
            firstSeenMillis = existing?.firstSeenMillis ?: clock(),
        )
        save(accountId, records.filterNot { it.purchaseToken == purchaseToken } + record)
    }

    fun remove(accountId: String, purchaseToken: String) {
        val records = load(accountId)
        if (records.none { it.purchaseToken == purchaseToken }) return
        save(accountId, records.filterNot { it.purchaseToken == purchaseToken })
    }

    /** Keeps only the records whose token Play still reports. */
    fun retainTokens(accountId: String, tokens: Set<String>) {
        val records = load(accountId)
        val kept = records.filter { it.purchaseToken in tokens }
        if (kept.size != records.size) save(accountId, kept)
    }

    private fun save(accountId: String, records: List<PendingPurchaseRecord>) {
        if (records.isEmpty()) {
            store.remove(key(accountId))
        } else {
            store.putString(key(accountId), json.encodeToString(serializer, records))
        }
    }

    private fun key(accountId: String) = "$KEY_PREFIX$accountId"

    companion object {
        const val KEY_PREFIX = "billing_pending_purchases__"

        /** Play refunds unacknowledged purchases after 3 days; a week covers slow pending payments too. */
        const val MAX_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
