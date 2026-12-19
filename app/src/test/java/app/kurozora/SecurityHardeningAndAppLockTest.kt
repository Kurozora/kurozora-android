package app.kurozora

import app.kurozora.core.auth.AppLockManager
import app.kurozora.core.diagnostics.KurozoraSentry
import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningAndAppLockTest {

    @Test
    fun appLockManager_enforcesColdStartAndBackgroundTimeoutRules() {
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        var nowMs = 10_000L

        // Disabled by default -> not locked
        val initialManager = AppLockManager(settingsManager = settings, clockElapsedMs = { nowMs })
        assertFalse(initialManager.isLocked.value)

        // Enable with 60s timeout
        initialManager.setAppLockEnabled(true)
        initialManager.setTimeoutSeconds(60)
        assertFalse(initialManager.isLocked.value)

        // Background for 30s -> still unlocked
        initialManager.onAppBackgrounded()
        nowMs += 30_000L
        initialManager.onAppForegrounded()
        assertFalse(initialManager.isLocked.value)

        // Background for 65s -> locks!
        initialManager.onAppBackgrounded()
        nowMs += 65_000L
        initialManager.onAppForegrounded()
        assertTrue(initialManager.isLocked.value)

        // Unlock -> clears lock
        initialManager.unlock()
        assertFalse(initialManager.isLocked.value)

        // Timeout 0s -> locks immediately on background/foreground
        initialManager.setTimeoutSeconds(0)
        initialManager.onAppBackgrounded()
        initialManager.onAppForegrounded()
        assertTrue(initialManager.isLocked.value)

        // Cold launch with enabled setting -> starts locked
        val coldStartManager = AppLockManager(settingsManager = settings, clockElapsedMs = { nowMs })
        assertTrue(coldStartManager.isLocked.value)

        // Disabling clears lock immediately
        coldStartManager.setAppLockEnabled(false)
        assertFalse(coldStartManager.isLocked.value)
    }

    @Test
    fun logAndSentryScrubbers_redactPasskeyTwoFactorAndPasswordChangeSecrets() {
        val samplePayload = """
            {"passkey":"secret-assertion-json","credential":"cred-blob","siwa_token":"apple-jwt-123",
            "new_password":"NewSecret1!","new_password_confirmation":"NewSecret1!",
            "setupKey":"JBSWY3DPEHPK3PXP","setupURL":"otpauth://totp/Kurozora:a@b.c?secret=JBSWY3DPEHPK3PXP",
            "attestationObject":"att-123","authenticatorData":"auth-456","clientDataJSON":"cdj-789","signature":"sig-000"}
        """.trimIndent()

        val logClean = SanitizingMemoryBufferSink.sanitize(samplePayload)
        val sentryClean = KurozoraSentry.scrubSensitiveString(samplePayload).orEmpty()

        val leakedTokens = listOf(
            "secret-assertion-json",
            "cred-blob",
            "apple-jwt-123",
            "NewSecret1!",
            "JBSWY3DPEHPK3PXP",
            "att-123",
            "auth-456",
            "cdj-789",
            "sig-000",
        )
        leakedTokens.forEach { secret ->
            assertFalse("Log scrubber leaked: $secret", logClean.contains(secret))
            assertFalse("Sentry scrubber leaked: $secret", sentryClean.contains(secret))
        }
    }

    @Test
    fun accountManager_emitsReactiveSessionExpiredEvent() = runBlocking {
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val manager = AccountManager(settings)

        val waiter = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000L) {
                manager.sessionExpiredEvents.first()
            }
        }
        manager.notifySessionExpired()
        waiter.await()
    }

    @Test
    fun settingsSearchIndex_includesAllNewAccountSecurityRows() {
        val keys = buildSettingsSearchIndex(isAuthenticated = true).map { it.key }.toSet()
        assertTrue(SettingsPrefKeys.ACCOUNT_EMAIL_VERIFICATION in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_USERNAME_EMAIL in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_PASSWORD_RESET in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_2FA in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_PASSKEYS in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_APP_LOCK in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_APP_LOCK_TIMEOUT in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_CHILD in keys)
        assertTrue(SettingsPrefKeys.ACCOUNT_FAMILY_WEB in keys)
    }
}
