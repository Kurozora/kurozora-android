package app.kurozora.ui.screens.kotodama

import app.kurozora.core.settings.KeyValueStore
import java.util.UUID

/**
 * Persists the anonymous guest session identifier sent as `X-Kurozora-Guest-Token` so signed-out
 * players can start, resume and finish Unlimited and Versus Kotodama games.
 *
 * The token is a random UUID with no link to any account, and it is never sent for signed-in users.
 */
class KotodamaGuestTokenStore(
    private val store: KeyValueStore,
    private val generator: () -> String = { UUID.randomUUID().toString() },
) {
    /** Returns the stored guest token, creating and persisting a new one on first use. */
    fun getOrCreate(): String {
        store.getStringOrNull(KEY)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val token = generator()
        store.putString(KEY, token)
        return token
    }

    companion object {
        const val KEY = "app.kurozora.kotodama_guest_token"
    }
}
