package app.kurozora.core.diagnostics

import android.app.Application
import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.BuildConfig
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.android.core.SentryAndroid

/**
 * Privacy-first Sentry crash reporting integration for Kurozora Android.
 *
 * - Initializes ONLY when `BuildConfig.SENTRY_DSN` is non-blank AND the user has opted in
 *   via [SettingsManager.isCrashReportingEnabled].
 * - Never sends default PII, screenshots, or view hierarchies.
 * - Scrubs tokens, headers, cookies, passwords, emails, OTPs, recovery codes, challenge tokens,
 *   and sensitive query/form parameters from every event and breadcrumb prior to transmission.
 */
object KurozoraSentry {

    private val BEARER_FALLBACK_PATTERN = Regex(
        """(\bBearer\s+)([^\s,;'"&]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val SENSITIVE_KEY_TOKENS = listOf(
        "authorization",
        "x-api-key",
        "api_key",
        "apikey",
        "cookie",
        "set-cookie",
        "password",
        "passwd",
        "pwd",
        "email",
        "otp",
        "otpauth",
        "two_factor_secret",
        "twofactorsecret",
        "recoverycode",
        "recovery_code",
        "recovery-code",
        "recoverycodes",
        "recovery_codes",
        "challengetoken",
        "challenge_token",
        "challenge-token",
        "siwa_token",
        "siwatoken",
        "new_password",
        "newpassword",
        "passkey",
        "credential",
        "setupkey",
        "setup_key",
        "setupurl",
        "setup_url",
        "attestationobject",
        "authenticatordata",
        "clientdatajson",
        "signature",
        "token",
        "secret",
    )

    /**
     * Pure-Kotlin initialization gate: returns `true` only when a non-blank DSN is configured
     * AND the user has crash reporting enabled.
     */
    fun shouldInitializeSentry(dsn: String?, crashReportingEnabled: Boolean): Boolean =
        !dsn.isNullOrBlank() && crashReportingEnabled

    /**
     * Pure-Kotlin sensitive string scrubber stripping Bearer tokens, `Authorization`, `X-API-Key`,
     * `Cookie`, `Set-Cookie`, `password`, `email`, `otp`, `recoveryCode`, `challengeToken`,
     * and `token=` query/form parameters.
     */
    fun scrubSensitiveString(input: String?): String? {
        if (input == null) return null
        if (input.isEmpty()) return input
        var scrubbed = SanitizingMemoryBufferSink.sanitize(input)
        scrubbed = BEARER_FALLBACK_PATTERN.replace(scrubbed) { match ->
            val value = match.groupValues[2]
            if (value.startsWith("[REDACTED")) match.value else "${match.groupValues[1]}[REDACTED...]"
        }
        return scrubbed
    }

    private fun isSensitiveKey(key: String?): Boolean {
        val normalized = key?.trim()?.lowercase() ?: return false
        return SENSITIVE_KEY_TOKENS.any { token ->
            normalized == token || normalized.contains(token)
        }
    }

    internal fun scrubEvent(event: SentryEvent): SentryEvent {
        event.user = null

        event.message?.let { msg ->
            msg.formatted = scrubSensitiveString(msg.formatted)
            msg.message = scrubSensitiveString(msg.message)
            msg.params = msg.params?.map { scrubSensitiveString(it).orEmpty() }
        }

        event.exceptions?.forEach { exception ->
            exception.value = scrubSensitiveString(exception.value)
        }

        event.breadcrumbs?.forEach { breadcrumb ->
            scrubBreadcrumb(breadcrumb)
        }

        event.request?.let { request ->
            request.url = scrubSensitiveString(request.url)
            request.queryString = scrubSensitiveString(request.queryString)
            request.cookies = null
            request.headers = request.headers?.mapValues { (key, value) ->
                if (isSensitiveKey(key)) "[REDACTED]" else scrubSensitiveString(value).orEmpty()
            }
            val rawData = request.data
            if (rawData is String) {
                request.data = scrubSensitiveString(rawData)
            } else if (rawData != null) {
                request.data = scrubSensitiveString(rawData.toString())
            }
        }

        event.tags?.entries?.toList()?.forEach { (key, value) ->
            val clean = if (isSensitiveKey(key)) "[REDACTED]" else scrubSensitiveString(value).orEmpty()
            event.setTag(key, clean)
        }

        event.extras?.entries?.toList()?.forEach { (key, value) ->
            when {
                isSensitiveKey(key) -> event.setExtra(key, "[REDACTED]")
                value is String -> event.setExtra(key, scrubSensitiveString(value).orEmpty())
            }
        }

        return event
    }

    internal fun scrubBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
        breadcrumb.message = scrubSensitiveString(breadcrumb.message)
        breadcrumb.data.entries.toList().forEach { (key, value) ->
            when {
                isSensitiveKey(key) -> breadcrumb.setData(key, "[REDACTED]")
                value is String -> breadcrumb.setData(key, scrubSensitiveString(value).orEmpty())
            }
        }
        return breadcrumb
    }

    fun initializeIfEnabled(application: Application, settingsManager: SettingsManager) {
        val dsn = BuildConfig.SENTRY_DSN
        if (!shouldInitializeSentry(dsn, settingsManager.isCrashReportingEnabled())) return
        runCatching {
            SentryAndroid.init(application) { options ->
                options.dsn = dsn
                options.isSendDefaultPii = false
                options.environment = if (BuildConfig.DEBUG) "debug" else "production"
                options.release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                options.isAttachScreenshot = false
                options.isAttachViewHierarchy = false
                options.isEnableAutoSessionTracking = true
                options.setBeforeSend { event, _ -> scrubEvent(event) }
                options.setBeforeBreadcrumb { breadcrumb, _ -> scrubBreadcrumb(breadcrumb) }
            }
        }
    }

    fun setEnabled(application: Application, settingsManager: SettingsManager, enabled: Boolean) {
        settingsManager.setCrashReportingEnabled(enabled)
        if (!enabled) {
            runCatching { Sentry.close() }
        } else {
            initializeIfEnabled(application, settingsManager)
        }
    }
}
