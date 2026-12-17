package app.kurozora

import androidx.compose.ui.text.AnnotatedString
import app.kurozora.core.diagnostics.KurozoraSentry
import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.auth.RecoveryCodeVisualTransformation
import app.kurozora.ui.screens.auth.TotpVisualTransformation
import app.kurozora.ui.screens.auth.TwoFactorErrorType
import app.kurozora.ui.screens.auth.TwoFactorFormatter
import app.kurozora.ui.screens.auth.TwoFactorInputMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.user.User
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.logging.LogLevel
import kurozorakit.shared.logging.LogPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TwoFactorAuthTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(10L)
            }
        }
    }

    private fun apiErrorBody(id: Int, status: Int, title: String, detail: String): String =
        """{"meta":{"version":"1.0.0"},"errors":[{"id":$id,"status":$status,"title":"$title","detail":"$detail"}]}"""

    // -------------------------------------------------------------------------
    // 1. TwoFactorFormatter Sanitization, Formatting & Validation
    // -------------------------------------------------------------------------

    @Test
    fun twoFactorFormatter_sanitizesFormatsAndValidatesTotpAndRecoveryCodes() {
        // TOTP sanitization & formatting
        assertEquals("", TwoFactorFormatter.sanitizeTotpInput("abc-!@# "))
        assertEquals("123456", TwoFactorFormatter.sanitizeTotpInput(" 123-456789 "))
        assertEquals("12", TwoFactorFormatter.formatTotp("12"))
        assertEquals("123", TwoFactorFormatter.formatTotp("123"))
        assertEquals("123 4", TwoFactorFormatter.formatTotp("1234"))
        assertEquals("123 456", TwoFactorFormatter.formatTotp("123456"))
        assertEquals("123 456", TwoFactorFormatter.formatTotp("12345678"))

        // TOTP validation
        assertTrue(TwoFactorFormatter.isValidTotp("123456"))
        assertTrue(TwoFactorFormatter.isValidTotp("123 456"))
        assertTrue(TwoFactorFormatter.isValidTotp(" 000 999 "))
        assertFalse(TwoFactorFormatter.isValidTotp(""))
        assertFalse(TwoFactorFormatter.isValidTotp("12345"))
        assertFalse(TwoFactorFormatter.isValidTotp("1234567"))
        assertFalse(TwoFactorFormatter.isValidTotp("12345a"))
        assertFalse(TwoFactorFormatter.isValidTotp("123-456"))

        // Recovery code sanitization & formatting (case-preserving ASCII alphanumeric, max 20)
        assertEquals("AbCdEfGhIj1234567890", TwoFactorFormatter.sanitizeRecoveryInput("AbCdEfGhIj-1234567890!@#EXTRA"))
        assertEquals("AbCdEfGhIj", TwoFactorFormatter.formatRecoveryCode("AbCdEfGhIj"))
        assertEquals("AbCdEfGhIj-1", TwoFactorFormatter.formatRecoveryCode("AbCdEfGhIj1"))
        assertEquals("AbCdEfGhIj-1234567890", TwoFactorFormatter.formatRecoveryCode("AbCdEfGhIj1234567890"))
        assertEquals("AbCdEfGhIj-1234567890", TwoFactorFormatter.formatRecoveryCode("AbCdEfGhIj-1234567890"))

        // Recovery code validation (20 raw ASCII alphanumerics OR XXXXXXXXXX-XXXXXXXXXX)
        assertTrue(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhIj1234567890"))
        assertTrue(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhIj-1234567890"))
        assertTrue(TwoFactorFormatter.isValidRecoveryCode("  AbCdEfGhIj-1234567890  "))
        assertFalse(TwoFactorFormatter.isValidRecoveryCode(""))
        assertFalse(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhIj-123456789"))
        assertFalse(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhI-j1234567890"))
        assertFalse(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhIj--1234567890"))
        assertFalse(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhIj_1234567890"))
        assertFalse(TwoFactorFormatter.isValidRecoveryCode("AbCdEfGhIj12345678901"))
    }

    // -------------------------------------------------------------------------
    // 2. VisualTransformation OffsetMapping Monotonicity & Bounds (0..25 chars)
    // -------------------------------------------------------------------------

    @Test
    fun visualTransformations_produceValidMonotonicOffsetMappingsAcrossLengths0To25() {
        val sampleDigits = "1234567890123456789012345"
        val sampleAlnum = "AbCdEfGhIj1234567890ZzYyX"

        for (len in 0..25) {
            val rawTotp = sampleDigits.substring(0, len)
            val totpTransformed = TotpVisualTransformation.filter(AnnotatedString(rawTotp))
            val totpText = totpTransformed.text.text
            assertEquals(TwoFactorFormatter.formatTotp(rawTotp), totpText)

            var prevOrigToTrans = -1
            for (offset in 0..rawTotp.length) {
                val mapped = totpTransformed.offsetMapping.originalToTransformed(offset)
                assertTrue("TOTP originalToTransformed($offset) out of bounds [0..${totpText.length}]: $mapped", mapped in 0..totpText.length)
                assertTrue("TOTP originalToTransformed must be monotonic at len=$len, offset=$offset", mapped >= prevOrigToTrans)
                prevOrigToTrans = mapped
            }

            var prevTransToOrig = -1
            for (offset in 0..totpText.length) {
                val mapped = totpTransformed.offsetMapping.transformedToOriginal(offset)
                assertTrue("TOTP transformedToOriginal($offset) out of bounds [0..${rawTotp.length}]: $mapped", mapped in 0..rawTotp.length)
                assertTrue("TOTP transformedToOriginal must be monotonic at len=$len, offset=$offset", mapped >= prevTransToOrig)
                prevTransToOrig = mapped
            }

            val rawRecovery = sampleAlnum.substring(0, len)
            val recTransformed = RecoveryCodeVisualTransformation.filter(AnnotatedString(rawRecovery))
            val recText = recTransformed.text.text
            assertEquals(TwoFactorFormatter.formatRecoveryCode(rawRecovery), recText)

            var prevRecO2T = -1
            for (offset in 0..rawRecovery.length) {
                val mapped = recTransformed.offsetMapping.originalToTransformed(offset)
                assertTrue("Recovery originalToTransformed($offset) out of bounds [0..${recText.length}]: $mapped", mapped in 0..recText.length)
                assertTrue("Recovery originalToTransformed must be monotonic at len=$len, offset=$offset", mapped >= prevRecO2T)
                prevRecO2T = mapped
            }

            var prevRecT2O = -1
            for (offset in 0..recText.length) {
                val mapped = recTransformed.offsetMapping.transformedToOriginal(offset)
                assertTrue("Recovery transformedToOriginal($offset) out of bounds [0..${rawRecovery.length}]: $mapped", mapped in 0..rawRecovery.length)
                assertTrue("Recovery transformedToOriginal must be monotonic at len=$len, offset=$offset", mapped >= prevRecT2O)
                prevRecT2O = mapped
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. AuthViewModel Full TOTP Flow
    // -------------------------------------------------------------------------

    @Test
    fun authViewModel_fullTotpFlowValidatesClientSideHandles40022AndCompletesSignIn() = runBlocking {
        val challengeCalls = AtomicInteger(0)
        val lastToken = AtomicReference<String?>(null)
        val lastOtp = AtomicReference<String?>(null)
        val lastRecovery = AtomicReference<String?>(null)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireTwoFactorOnSignIn = true
                onRoute("users/two-factor-challenge") { req, state ->
                    challengeCalls.incrementAndGet()
                    lastToken.set(req.formParam("challenge_token"))
                    lastOtp.set(req.formParam("otp"))
                    lastRecovery.set(req.formParam("recovery_code"))
                    if (req.formParam("otp") == "654321") {
                        val userJson = json.encodeToString(state.currentUser())
                        MockRouteResponse(200, """{"data":[$userJson],"authenticationToken":"99|totp_live_token"}""")
                    } else {
                        MockRouteResponse(
                            statusCode = 422,
                            body = apiErrorBody(
                                id = 40022,
                                status = 422,
                                title = "Invalid Code",
                                detail = "The provided two-factor authentication code was invalid.",
                            ),
                        )
                    }
                }
            }
            .build()

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val vm = AuthViewModel(kit, accountManager)
        vm.updateEmail("tester@kurozora.app")
        vm.updatePassword("Password123!")

        var authedUser: User? = null
        var authedToken: String? = null
        vm.signIn { u, t -> authedUser = u; authedToken = t }

        val entered = withTimeout(5_000L) {
            vm.state.first { it.twoFactorChallenge != null }
        }
        val challengeToken = entered.twoFactorChallenge!!.challengeToken
        assertTrue(challengeToken.isNotBlank())
        assertEquals(TwoFactorInputMode.TOTP, entered.twoFactorChallenge!!.inputMode)
        assertNull(authedUser)

        // Short code rejected client-side (0 network requests)
        vm.updateTwoFactorInput("123")
        vm.submitTwoFactor { u, t -> authedUser = u; authedToken = t }
        assertEquals(0, challengeCalls.get())
        assertEquals(TwoFactorErrorType.INVALID_TOTP_FORMAT, vm.state.value.twoFactorChallenge?.errorType)
        assertNotNull(vm.state.value.twoFactorChallenge?.errorMessage)

        // Wrong 6-digit code -> API 40022 keeps challengeToken, increments failedAttempts, shows inline error
        vm.updateTwoFactorInput("111 222")
        assertEquals("111222", vm.state.value.twoFactorChallenge?.rawInput)
        assertEquals("111 222", vm.state.value.twoFactorChallenge?.formattedInput)
        vm.submitTwoFactor { u, t -> authedUser = u; authedToken = t }
        awaitUntil { challengeCalls.get() == 1 && vm.state.value.twoFactorChallenge?.isLoading == false }

        val afterWrong = vm.state.value.twoFactorChallenge
        assertNotNull("API 40022 must keep challenge active", afterWrong)
        assertEquals(challengeToken, afterWrong!!.challengeToken)
        assertEquals(1, afterWrong.failedAttempts)
        assertEquals("The provided two-factor authentication code was invalid.", afterWrong.errorMessage)
        assertNull(authedUser)

        // Valid 6-digit TOTP succeeds, persists to AccountManager, invokes onAuthenticated
        vm.updateTwoFactorInput("654321")
        assertNull("Editing input clears previous inline error", vm.state.value.twoFactorChallenge?.errorMessage)
        vm.submitTwoFactor { u, t -> authedUser = u; authedToken = t }
        awaitUntil { authedUser != null }

        assertEquals(2, challengeCalls.get())
        assertEquals(challengeToken, lastToken.get())
        assertEquals("654321", lastOtp.get())
        assertNull(lastRecovery.get())
        assertEquals("99|totp_live_token", authedToken)
        assertNull(vm.state.value.twoFactorChallenge)
        assertTrue(accountManager.hasActiveSession())
        assertEquals("99|totp_live_token", accountManager.activeAccount.value?.token)
    }

    // -------------------------------------------------------------------------
    // 4. AuthViewModel Recovery Code Flow
    // -------------------------------------------------------------------------

    @Test
    fun authViewModel_recoveryCodeFlowFormatsHyphenatedPayloadAndCompletesSignIn() = runBlocking {
        val sentOtp = AtomicReference<String?>(null)
        val sentRecovery = AtomicReference<String?>(null)
        val challengeCalls = AtomicInteger(0)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireTwoFactorOnSignIn = true
                onRoute("users/two-factor-challenge") { req, state ->
                    challengeCalls.incrementAndGet()
                    sentOtp.set(req.formParam("otp"))
                    sentRecovery.set(req.formParam("recovery_code"))
                    val userJson = json.encodeToString(state.currentUser())
                    MockRouteResponse(200, """{"data":[$userJson],"authenticationToken":"88|recovery_live_token"}""")
                }
            }
            .build()

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val vm = AuthViewModel(kit, accountManager)
        vm.updateEmail("recovery@kurozora.app")
        vm.updatePassword("SecretPass!")

        vm.signIn { _, _ -> }
        val entered = withTimeout(5_000L) {
            vm.state.first { it.twoFactorChallenge != null }
        }
        val originalToken = entered.twoFactorChallenge!!.challengeToken

        // Trigger a validation error in TOTP mode, then toggle to RECOVERY
        vm.updateTwoFactorInput("12")
        vm.submitTwoFactor { _, _ -> }
        assertEquals(TwoFactorErrorType.INVALID_TOTP_FORMAT, vm.state.value.twoFactorChallenge?.errorType)

        vm.toggleUseRecoveryCode()
        val recState = vm.state.value.twoFactorChallenge!!
        assertEquals(TwoFactorInputMode.RECOVERY, recState.inputMode)
        assertEquals(originalToken, recState.challengeToken)
        assertEquals("", recState.rawInput)
        assertNull(recState.errorMessage)
        assertNull(recState.errorType)
        assertTrue(vm.state.value.useRecoveryCode)

        // Short recovery code rejected client-side (0 network requests)
        vm.updateTwoFactorInput("AbCdEfGhIj12345")
        vm.submitTwoFactor { _, _ -> }
        assertEquals(0, challengeCalls.get())
        assertEquals(TwoFactorErrorType.INVALID_RECOVERY_FORMAT, vm.state.value.twoFactorChallenge?.errorType)

        // Valid 20-char case-sensitive recovery code formatted as XXXXXXXXXX-XXXXXXXXXX
        vm.updateTwoFactorInput("AbCdEfGhIj1234567890")
        assertEquals("AbCdEfGhIj1234567890", vm.state.value.twoFactorChallenge?.rawInput)
        assertEquals("AbCdEfGhIj-1234567890", vm.state.value.twoFactorChallenge?.formattedInput)
        assertTrue(vm.state.value.twoFactorChallenge!!.isSubmittable)

        var authedToken: String? = null
        vm.submitTwoFactor { _, token -> authedToken = token }
        awaitUntil { authedToken != null }

        assertEquals(1, challengeCalls.get())
        assertNull("otp must be null when submitting recovery_code", sentOtp.get())
        assertEquals("AbCdEfGhIj-1234567890", sentRecovery.get())
        assertEquals("88|recovery_live_token", authedToken)
        assertNull(vm.state.value.twoFactorChallenge)
    }

    // -------------------------------------------------------------------------
    // 5. Expiration (40001 & 401), Non-Expiration 40022 Guard & Cancellation Safety
    // -------------------------------------------------------------------------

    @Test
    fun authViewModel_handles40001And401ExpirationWithoutFalsePositiveOn40022AndCancelsSafely() = runBlocking {
        // Static error classifier checks
        assertTrue(AuthViewModel.isTwoFactorChallengeExpired(KurozoraError.ApiError("40001", "Session expired")))
        assertTrue(AuthViewModel.isTwoFactorChallengeExpired(KurozoraError.AuthenticationError("Authentication failed")))
        assertFalse(
            "40022 with 'expired' in detail text must NOT exit 2FA",
            AuthViewModel.isTwoFactorChallengeExpired(
                KurozoraError.ApiError("40022", "Your TOTP code has expired; please try the next code."),
            ),
        )
        // Generic "API error" fallback maps to localized TwoFactorErrorType
        val (_, totpFallbackType) = AuthViewModel.resolveTwoFactorInlineError(
            KurozoraError.ApiError("40022", "API error"),
            TwoFactorInputMode.TOTP,
        )
        assertEquals(TwoFactorErrorType.INVALID_TOTP_CODE, totpFallbackType)
        val (_, recFallbackType) = AuthViewModel.resolveTwoFactorInlineError(
            KurozoraError.ApiError("40022", ""),
            TwoFactorInputMode.RECOVERY,
        )
        assertEquals(TwoFactorErrorType.INVALID_RECOVERY_CODE, recFallbackType)

        // (A) API 40022 whose message contains "expired" stays inline in 2FA
        val kit40022ExpiredWord = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireTwoFactorOnSignIn = true
                onRoute("users/two-factor-challenge") { _, _ ->
                    MockRouteResponse(
                        statusCode = 422,
                        body = apiErrorBody(
                            id = 40022,
                            status = 422,
                            title = "Expired Code",
                            detail = "Your 6-digit code has expired. Please enter the current code.",
                        ),
                    )
                }
            }
            .build()
        val vm40022 = AuthViewModel(kit40022ExpiredWord)
        vm40022.updateEmail("keep@kurozora.app")
        vm40022.updatePassword("Password123!")
        vm40022.signIn { _, _ -> }
        withTimeout(5_000L) { vm40022.state.first { it.twoFactorChallenge != null } }
        val token40022 = vm40022.state.value.twoFactorChallenge!!.challengeToken
        vm40022.updateTwoFactorInput("123456")
        vm40022.submitTwoFactor { _, _ -> }
        awaitUntil { vm40022.state.value.twoFactorChallenge?.failedAttempts == 1 }
        assertEquals(token40022, vm40022.state.value.twoFactorChallenge?.challengeToken)
        assertEquals(
            "Your 6-digit code has expired. Please enter the current code.",
            vm40022.state.value.twoFactorChallenge?.errorMessage,
        )

        // (B) API 40001 exits 2FA with SESSION_EXPIRED & preserves email
        val kit40001 = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireTwoFactorOnSignIn = true
                onRoute("users/two-factor-challenge") { _, _ ->
                    MockRouteResponse(
                        statusCode = 422,
                        body = apiErrorBody(
                            id = 40001,
                            status = 422,
                            title = "Expired Challenge",
                            detail = "Two-factor challenge has expired.",
                        ),
                    )
                }
            }
            .build()
        val vm40001 = AuthViewModel(kit40001)
        vm40001.updateEmail("expired40001@kurozora.app")
        vm40001.updatePassword("Password123!")
        vm40001.signIn { _, _ -> }
        withTimeout(5_000L) { vm40001.state.first { it.twoFactorChallenge != null } }
        vm40001.updateTwoFactorInput("123456")
        vm40001.submitTwoFactor { _, _ -> }
        awaitUntil { vm40001.state.value.twoFactorChallenge == null && vm40001.state.value.errorType != null }
        assertEquals(TwoFactorErrorType.SESSION_EXPIRED, vm40001.state.value.errorType)
        assertEquals(AuthViewModel.EXPIRED_SESSION_MESSAGE, vm40001.state.value.errorMessage)
        assertEquals("expired40001@kurozora.app", vm40001.state.value.email)

        // (C) HTTP 401 (KurozoraError.AuthenticationError) exits 2FA with SESSION_EXPIRED & preserves email
        val kit401 = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireTwoFactorOnSignIn = true
                overrideStatus("users/two-factor-challenge", 401)
            }
            .build()
        val vm401 = AuthViewModel(kit401)
        vm401.updateEmail("expired401@kurozora.app")
        vm401.updatePassword("Password123!")
        vm401.signIn { _, _ -> }
        withTimeout(5_000L) { vm401.state.first { it.twoFactorChallenge != null } }
        vm401.updateTwoFactorInput("123456")
        vm401.submitTwoFactor { _, _ -> }
        awaitUntil { vm401.state.value.twoFactorChallenge == null && vm401.state.value.errorType != null }
        assertEquals(TwoFactorErrorType.SESSION_EXPIRED, vm401.state.value.errorType)
        assertEquals("expired401@kurozora.app", vm401.state.value.email)

        // (D) Cancellation safety: cancelTwoFactor() during in-flight submitTwoFactor prevents delayed auth
        val requestStarted = CompletableDeferred<Unit>()
        val allowResponse = CompletableDeferred<Unit>()
        val kitDelayed = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireTwoFactorOnSignIn = true
                onRoute("users/two-factor-challenge") { _, state ->
                    requestStarted.complete(Unit)
                    allowResponse.await()
                    val userJson = json.encodeToString(state.currentUser())
                    MockRouteResponse(200, """{"data":[$userJson],"authenticationToken":"77|stale_token"}""")
                }
            }
            .build()
        val cancelAccountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val vmCancel = AuthViewModel(kitDelayed, cancelAccountManager)
        vmCancel.updateEmail("cancel@kurozora.app")
        vmCancel.updatePassword("Password123!")
        vmCancel.signIn { _, _ -> }
        withTimeout(5_000L) { vmCancel.state.first { it.twoFactorChallenge != null } }

        var authenticatedAfterCancel = false
        vmCancel.updateTwoFactorInput("123456")
        vmCancel.submitTwoFactor { _, _ -> authenticatedAfterCancel = true }
        withTimeout(5_000L) { requestStarted.await() }
        assertTrue(vmCancel.state.value.twoFactorChallenge!!.isLoading)

        vmCancel.cancelTwoFactor()
        assertNull(vmCancel.state.value.twoFactorChallenge)
        assertEquals("cancel@kurozora.app", vmCancel.state.value.email)
        assertEquals("Password123!", vmCancel.state.value.password)

        // Release delayed 200 response and confirm callback + accountManager are NOT invoked
        allowResponse.complete(Unit)
        delay(80L)
        assertFalse("Delayed 200 after cancelTwoFactor() must NOT authenticate user", authenticatedAfterCancel)
        assertFalse("Delayed 200 after cancelTwoFactor() must NOT save session", cancelAccountManager.hasActiveSession())
    }

    // -------------------------------------------------------------------------
    // 6. SanitizingMemoryBufferSink & KurozoraSentry 2FA Secret Scrubbing
    // -------------------------------------------------------------------------

    @Test
    fun logAndSentryScrubbers_redactOtpauthTwoFactorSecretAndRecoveryCodesArrays() {
        val sink = SanitizingMemoryBufferSink(capacity = 10, minLogLevel = LogLevel.VERBOSE)
        val sensitivePayload = """
            QR=otpauth://totp/Kurozora:alice@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Kurozora
            {"two_factor_secret":"BASE32SECRETVALUE123","twoFactorSecret":"CAMELSECRET456","recovery_codes":["AbCdEfGhIj-1234567890","ZyXwVuTsRq-0987654321"],"recoveryCodes":["MnOpQrStUv-1122334455"]}
            two_factor_secret=QUERY_SECRET_789&recovery_codes=PLAIN_REC_CODE_000
        """.trimIndent()

        sink.log(
            LogPacket(
                timestamp = Instant.fromEpochMilliseconds(2000L),
                level = LogLevel.DEBUG,
                tag = "[2FA]",
                message = sensitivePayload,
            )
        )

        val sanitized = sink.snapshot().single().message
        val sentryScrubbed = KurozoraSentry.scrubSensitiveString(sensitivePayload).orEmpty()

        val secrets = listOf(
            "JBSWY3DPEHPK3PXP",
            "BASE32SECRETVALUE123",
            "CAMELSECRET456",
            "AbCdEfGhIj-1234567890",
            "ZyXwVuTsRq-0987654321",
            "MnOpQrStUv-1122334455",
            "QUERY_SECRET_789",
            "PLAIN_REC_CODE_000",
            "alice@example.com",
            "otpauth://totp/",
        )
        secrets.forEach { secret ->
            assertFalse("Secret '$secret' leaked in SanitizingMemoryBufferSink: $sanitized", sanitized.contains(secret))
            assertFalse("Secret '$secret' leaked in KurozoraSentry: $sentryScrubbed", sentryScrubbed.contains(secret))
        }
        assertTrue(sanitized.contains("[REDACTED_OTPAUTH]"))
        assertTrue(sentryScrubbed.contains("[REDACTED_OTPAUTH]"))
    }
}
