package app.kurozora.core.billing

import android.content.Context

/** `foss` (F-Droid) flavor: no proprietary billing code, purchases are unavailable. */
object BillingGatewayFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): BillingGateway = NoOpBillingGateway()
}
