package app.kurozora.test

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Suspends until [condition] holds, checking every [pollMs]. Fails with an [AssertionError]
 * naming [description] after [timeoutMs] instead of a bare timeout, so a failing wait says
 * what it was waiting for.
 */
suspend fun awaitUntil(
    timeoutMs: Long = 5_000L,
    pollMs: Long = 10L,
    description: String = "condition",
    condition: suspend () -> Boolean,
) {
    val met = withTimeoutOrNull(timeoutMs) {
        while (!condition()) delay(pollMs)
        true
    }
    if (met != true) throw AssertionError("Timed out after ${timeoutMs}ms waiting for $description")
}
