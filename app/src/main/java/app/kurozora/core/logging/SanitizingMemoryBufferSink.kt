package app.kurozora.core.logging

import kotlinx.coroutines.flow.Flow
import kurozorakit.shared.logging.LogLevel
import kurozorakit.shared.logging.LogPacket
import kurozorakit.shared.logging.Logger
import kurozorakit.shared.logging.MemoryBufferSink

/**
 * Sanitized in-memory log entry retaining zero raw [Throwable] instances (whose messages may
 * embed unredacted JSON payloads from `SerializationException` or HTTP error bodies).
 */
data class LogEntry(
    val timestamp: String,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val sanitizedThrowable: String? = null,
)

/**
 * In-memory ring-buffer log sink matching `kurozora-android`'s `SanitizingMemoryBufferSink`,
 * redacting Bearer tokens, Authorization/X-API-Key/Cookie headers, passwords, emails, OTPs,
 * recovery codes, challenge tokens, and `throwable.message` snippets before buffering.
 */
class SanitizingMemoryBufferSink(
    capacity: Int = 500,
    minLogLevel: LogLevel = LogLevel.VERBOSE,
) : Logger {
    private val delegate = MemoryBufferSink(capacity, minLogLevel)
    private val entriesLock = Any()
    private val safeCapacity = capacity.coerceAtLeast(1)
    private val sanitizedEntries = ArrayDeque<LogEntry>(safeCapacity)

    val logFlow: Flow<List<LogPacket>> = delegate.logFlow

    override fun log(packet: LogPacket) {
        if (packet.level.value < delegate.getMinLogLevel().value) return
        val sanitizedMessage = sanitize(packet.message)
        val sanitizedThrowable = packet.throwable?.let { err ->
            val name = err::class.simpleName ?: "Throwable"
            val msg = sanitize(err.message.orEmpty()).trim()
            if (msg.isNotEmpty()) "$name: $msg" else name
        }
        val combinedMessage = if (sanitizedThrowable != null) {
            "$sanitizedMessage | $sanitizedThrowable"
        } else {
            sanitizedMessage
        }
        val entry = LogEntry(
            timestamp = packet.timestamp.toString(),
            level = packet.level,
            tag = packet.tag,
            message = sanitizedMessage,
            sanitizedThrowable = sanitizedThrowable,
        )
        synchronized(entriesLock) {
            while (sanitizedEntries.size >= safeCapacity) {
                sanitizedEntries.removeFirst()
            }
            sanitizedEntries.addLast(entry)
        }
        delegate.log(
            packet.copy(
                message = combinedMessage,
                throwable = null,
            )
        )
    }

    override fun getMinLogLevel(): LogLevel = delegate.getMinLogLevel()

    override fun setMinLogLevel(level: LogLevel) {
        delegate.setMinLogLevel(level)
    }

    fun snapshot(): List<LogPacket> = delegate.snapshot()

    fun entries(): List<LogEntry> = synchronized(entriesLock) { sanitizedEntries.toList() }

    fun clear() {
        delegate.clear()
        synchronized(entriesLock) {
            sanitizedEntries.clear()
        }
    }

    companion object {
        private val AUTHORIZATION_HEADER_PATTERN = Regex(
            """(\bAuthorization\s*[:=]\s*)(?:(?:Bearer|Basic|Token)\s+)?([^\r\n,;"'\s]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val BEARER_PATTERN = Regex(
            """(\bBearer\s+)([A-Za-z0-9\-._~+/|]{8,}=*)""",
            RegexOption.IGNORE_CASE,
        )
        private val X_API_KEY_HEADER_PATTERN = Regex(
            """(\bX-API-Key\s*[:=]\s*)([^\r\n,;"'\s]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val COOKIE_HEADER_PATTERN = Regex(
            """(\b(?:Set-)?Cookie\s*[:=]\s*)([^\r\n]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val OTPAUTH_URI_PATTERN = Regex(
            """otpauth://[^\s"'<>]+""",
            RegexOption.IGNORE_CASE,
        )
        private val SECRET_ARRAY_FIELD_PATTERN = Regex(
            """(["']?(?:recovery[_-]?codes)["']?\s*[:=]\s*)\[[^\]]*]""",
            RegexOption.IGNORE_CASE,
        )
        private val QUOTED_SECRET_FIELD_PATTERN = Regex(
            """(["']?(?:new[_-]?password(?:[_-]?confirmation)?|password|passwd|pwd|otp|otp[_-]?code|two[_-]?factor[_-]?secret|setup[_-]?key|setup[_-]?url|recovery[_-]?codes?|challenge[_-]?token|access[_-]?token|refresh[_-]?token|siwa[_-]?token|passkey|credential|attestation[_-]?object|authenticator[_-]?data|client[_-]?data[_-]?json|signature|api[_-]?key|token|secret)["']?\s*[:=]\s*)(?:"[^"]*"|'[^']*')""",
            RegexOption.IGNORE_CASE,
        )
        private val UNQUOTED_SECRET_PARAM_PATTERN = Regex(
            """(\b(?:new[_-]?password(?:[_-]?confirmation)?|password|passwd|pwd|otp|otp[_-]?code|two[_-]?factor[_-]?secret|setup[_-]?key|setup[_-]?url|recovery[_-]?codes?|challenge[_-]?token|access[_-]?token|refresh[_-]?token|siwa[_-]?token|passkey|credential|attestation[_-]?object|authenticator[_-]?data|client[_-]?data[_-]?json|signature|api[_-]?key|token|secret)\s*[:=]\s*)([^\s&;,}"'\[\r\n]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val EMAIL_FIELD_PATTERN = Regex(
            """(["']?email["']?\s*[:=]\s*)(?:"[^"]*"|'[^']*'|[^\s&;,}"'\r\n]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val RAW_EMAIL_PATTERN = Regex(
            """\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b"""
        )

        fun sanitize(raw: String): String {
            if (raw.isEmpty()) return raw
            var result = raw
            result = OTPAUTH_URI_PATTERN.replace(result, "[REDACTED_OTPAUTH]")
            result = COOKIE_HEADER_PATTERN.replace(result) { "${it.groupValues[1]}[REDACTED]" }
            result = AUTHORIZATION_HEADER_PATTERN.replace(result) { "${it.groupValues[1]}[REDACTED...]" }
            result = BEARER_PATTERN.replace(result) { "${it.groupValues[1]}[REDACTED...]" }
            result = X_API_KEY_HEADER_PATTERN.replace(result) { "${it.groupValues[1]}[REDACTED...]" }
            result = SECRET_ARRAY_FIELD_PATTERN.replace(result) { "${it.groupValues[1]}[\"[REDACTED...]\"]" }
            result = QUOTED_SECRET_FIELD_PATTERN.replace(result) { "${it.groupValues[1]}\"[REDACTED...]\"" }
            result = UNQUOTED_SECRET_PARAM_PATTERN.replace(result) { "${it.groupValues[1]}[REDACTED...]" }
            result = EMAIL_FIELD_PATTERN.replace(result) { "${it.groupValues[1]}[REDACTED]" }
            result = RAW_EMAIL_PATTERN.replace(result, "[REDACTED_EMAIL]")
            return result
        }
    }
}
