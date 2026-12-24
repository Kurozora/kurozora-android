package app.kurozora.core.billing

import android.content.Context

/** `play` flavor: real Google Play Billing. */
object BillingGatewayFactory {
    fun create(context: Context): BillingGateway = PlayBillingGateway(context)
}
