package app.kurozora.core.logging

import kotlinx.coroutines.flow.Flow
import kurozorakit.shared.logging.LogLevel
import kurozorakit.shared.logging.LogPacket
import kurozorakit.shared.logging.Logger
import kurozorakit.shared.logging.MemoryBufferSink

/**
 * In-memory ring-buffer log sink matching `kurozora-android`'s `SanitizingMemoryBufferSink`,
 * redacting Bearer tokens, access tokens, and API keys before buffering.
 */
class SanitizingMemoryBufferSink(
    capacity: Int = 500,
    minLogLevel: LogLevel = LogLevel.VERBOSE,
) : Logger {
    private val delegate = MemoryBufferSink(capacity, minLogLevel)

    val logFlow: Flow<List<LogPacket>> = delegate.logFlow

    override fun log(packet: LogPacket) {
        delegate.log(packet.copy(message = sanitizeMessage(packet.message)))
    }

    override fun getMinLogLevel(): LogLevel = delegate.getMinLogLevel()

    override fun setMinLogLevel(level: LogLevel) {
        delegate.setMinLogLevel(level)
    }

    fun snapshot(): List<LogPacket> = delegate.snapshot()

    fun clear() = delegate.clear()

    private fun sanitizeMessage(message: String): String {
        var result = message
        result = TOKEN_PATTERN.replace(result) { match ->
            val value = match.groupValues[1]
            if (value.length <= 8) "***" else "${value.take(4)}...${value.takeLast(4)}"
        }
        result = BEARER_PATTERN.replace(result) { match ->
            val token = match.groupValues[2]
            val masked = if (token.length <= 8) "***" else "${token.take(4)}...${token.takeLast(4)}"
            "${match.groupValues[1]}$masked"
        }
        result = API_KEY_PATTERN.replace(result) { match ->
            val value = match.groupValues[1]
            if (value.length <= 8) "***" else "${value.take(4)}...${value.takeLast(4)}"
        }
        return result
    }

    companion object {
        private val TOKEN_PATTERN = Regex("""["']?token["']?\s*[:=]\s*["']([^"'\s]{16,})["']""", setOf(RegexOption.IGNORE_CASE))
        private val BEARER_PATTERN = Regex("""(Bearer\s+)([A-Za-z0-9\-._~+/|]{16,}=*)""")
        private val API_KEY_PATTERN = Regex("""["']?api[_-]?key["']?\s*[:=]\s*["']([^"'\s]{8,})["']""", setOf(RegexOption.IGNORE_CASE))
    }
}
