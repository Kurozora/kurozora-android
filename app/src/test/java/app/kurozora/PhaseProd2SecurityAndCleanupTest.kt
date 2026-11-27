package app.kurozora

import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.media.readBoundedUtf8
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.network.StaticConnectivityObserver
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.AesGcmCipher
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SessionCleanupUtils
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.MainActivity
import app.kurozora.ui.components.messages.FeedLinkPreviewResolver
import app.kurozora.ui.components.messages.isPublicIpAddress
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Instant
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.shared.logging.LogLevel
import kurozorakit.shared.logging.LogPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.net.InetAddress
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.KeyGenerator

class PhaseProd2SecurityAndCleanupTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun generateAes256Key() = KeyGenerator.getInstance("AES").apply {
        init(256)
    }.generateKey()

    // -------------------------------------------------------------------------
    // 1. AES-256-GCM Cipher & One-Time Plaintext Accounts Migration
    // -------------------------------------------------------------------------

    @Test
    fun aesGcmCipher_roundTripsDetectsTamperingAndRejectsWrongKey() {
        val key1 = generateAes256Key()
        val key2 = generateAes256Key()
        val plaintext = """[{"id":"101","token":"42|super_secret_token","username":"Luffy"}]"""

        val encrypted1 = AesGcmCipher.encrypt(plaintext, key1)
        val encrypted2 = AesGcmCipher.encrypt(plaintext, key1)

        assertTrue(encrypted1.startsWith(AesGcmCipher.VERSION_PREFIX))
        assertFalse(encrypted1.contains("super_secret_token"))
        assertNotEquals("Fresh random IV must produce distinct ciphertexts", encrypted1, encrypted2)
        assertEquals(plaintext, AesGcmCipher.decrypt(encrypted1, key1))
        assertEquals(plaintext, AesGcmCipher.decrypt(encrypted2, key1))

        // Wrong key must fail authentication cleanly (returns null, never throws)
        assertNull(AesGcmCipher.decrypt(encrypted1, key2))

        // Tampering with ciphertext/tag bytes must fail GCM authentication
        val rawBytes = Base64.getDecoder().decode(encrypted1.removePrefix(AesGcmCipher.VERSION_PREFIX))
        rawBytes[rawBytes.lastIndex] = (rawBytes[rawBytes.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = AesGcmCipher.VERSION_PREFIX + Base64.getEncoder().encodeToString(rawBytes)
        assertNull("Tampered GCM tag must fail decryption", AesGcmCipher.decrypt(tampered, key1))

        // Corrupt / unversioned input returns null cleanly
        assertNull(AesGcmCipher.decrypt("plaintext-legacy-value", key1))
        assertNull(AesGcmCipher.decrypt("v1:not-valid-base64!!!", key1))
    }

    @Test
    fun settingsManager_migratesLegacyPlaintextAccountsToSeparateAuthStoreAndDeletesPlaintext() {
        val rootStore = InMemoryKeyValueStore()
        val authStore = InMemoryKeyValueStore()

        val legacyAccounts = listOf(
            AccountUser(
                id = "101",
                token = "99|secret_bearer_token",
                username = "Zoro",
                profileUrl = null,
                userJson = "",
            )
        )
        rootStore.putString(SettingsManager.ACCOUNTS_KEY, Json.encodeToString(legacyAccounts))
        rootStore.putString(SettingsManager.ACTIVE_ACCOUNT_ID_KEY, "101")

        // Constructing SettingsManager with a separate authStore performs one-time migration
        val settingsManager = SettingsManager(rootStore = rootStore, authStore = authStore)

        // Plaintext accounts key MUST be permanently erased from rootStore
        assertNull(
            "Plaintext accounts key must be removed from rootStore after migration",
            rootStore.getStringOrNull(SettingsManager.ACCOUNTS_KEY),
        )
        // Migrated accounts MUST exist in authStore and decode cleanly
        assertNotNull(authStore.getStringOrNull(SettingsManager.ACCOUNTS_KEY))
        val migrated = settingsManager.getAccounts()
        assertEquals(1, migrated.size)
        assertEquals("101", migrated.first().id)
        assertEquals("99|secret_bearer_token", migrated.first().token)

        // Subsequent account writes go strictly to authStore, NEVER back to rootStore
        settingsManager.addOrUpdateAccount(
            AccountUser(id = "202", token = "100|new_secret", username = "Nami", profileUrl = null, userJson = "")
        )
        assertNull(rootStore.getStringOrNull(SettingsManager.ACCOUNTS_KEY))
        assertEquals(2, settingsManager.getAccounts().size)
    }

    // -------------------------------------------------------------------------
    // 2. Session Cleanup, Token ID Extraction & Complete Account Deletion
    // -------------------------------------------------------------------------

    @Test
    fun extractAccessTokenId_stripsSecretPartAndSignOutRevokesOnlyTokenId() = runBlocking {
        assertEquals("42", SessionCleanupUtils.extractAccessTokenId("42|superSecretBearerPart"))
        assertEquals("plain-id", SessionCleanupUtils.extractAccessTokenId("plain-id"))

        val revokedTokenPath = AtomicReference<String?>(null)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/access-tokens/42/delete") { request, _ ->
                revokedTokenPath.set(request.path)
                MockRouteResponse(200, """{"data":[]}""")
            }
        }
        val rootStore = InMemoryKeyValueStore()
        val authStore = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(rootStore, authStore)
        val accountManager = AccountManager(settingsManager)
        val offlineQueue = OfflineActionQueue(accountManager)
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        val appState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = accountManager,
            scope = testScope,
            settingsManager = settingsManager,
            offlineActionQueue = offlineQueue,
        )

        val user = kit.mockState!!.currentUser().copy(id = "101")
        appState.applyAuthenticatedUser(user, "42|superSecretBearerPart")
        appState.signOut()

        withTimeout(5_000L) {
            while (revokedTokenPath.get() == null || accountManager.activeAccount.value != null) {
                delay(10L)
            }
        }

        assertEquals("me/access-tokens/42/delete", revokedTokenPath.get()?.trimStart('/'))
        assertFalse(appState.isAuthenticated)
        assertNull(accountManager.activeAccount.value)
    }

    @Test
    fun completeAccountDeletion_removesAccountTokensScopedPrefsQueueAndResetsToGuest() {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
        }
        val rootStore = InMemoryKeyValueStore()
        val authStore = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(rootStore, authStore)
        val accountManager = AccountManager(settingsManager)
        val offlineQueue = OfflineActionQueue(accountManager)

        rootStore.putString(SearchViewModel.RECENT_SEARCHES_KEY, """["One Piece","Frieren"]""")

        val appState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = accountManager,
            settingsManager = settingsManager,
            offlineActionQueue = offlineQueue,
        )

        val user = kit.mockState!!.currentUser().copy(id = "555")
        appState.applyAuthenticatedUser(user, "55|secret_token_555")
        appState.selectTheme(KurozoraThemes.Sakura, showPremiumPrompt = false)
        offlineQueue.enqueue(QueuedAction.FavoriteToggle(kind = "shows", itemId = "1"))
        assertEquals(1, offlineQueue.pendingCount.value)
        assertTrue(rootStore.keys().any { it.startsWith("user_555__") })

        appState.completeAccountDeletion(deletedAccountId = "555")

        assertFalse(appState.isAuthenticated)
        assertEquals("", appState.currentUserId)
        assertEquals(SettingsManager.GUEST_SCOPE, settingsManager.activeScope.value)
        assertNull(accountManager.activeAccount.value)
        assertNull(settingsManager.getAccountById("555"))
        assertTrue(accountManager.getAllAccounts().isEmpty())
        assertFalse(rootStore.keys().any { it.startsWith("user_555__") })
        assertNull(rootStore.getStringOrNull(SearchViewModel.RECENT_SEARCHES_KEY))
        assertEquals(0, offlineQueue.pendingCount.value)
        assertEquals("/", appState.currentRoute)

        // Also verifies deletion cleanup when activeAccount was already cleared prior to call
        accountManager.addAccount(
            AccountUser(id = "777", token = "77|secret", username = "Sanji", profileUrl = null, userJson = "")
        )
        accountManager.logout()
        assertNotNull(settingsManager.getAccountById("777"))
        appState.completeAccountDeletion(deletedAccountId = "777")
        assertNull(settingsManager.getAccountById("777"))
    }

    // -------------------------------------------------------------------------
    // 3. SSRF IP-Address Hardening & Bounded HTTP Reads
    // -------------------------------------------------------------------------

    @Test
    fun isPublicIpAddress_blocksAllPrivateLoopbackLinkLocalCgnatUlaAndMappedAddresses() {
        val blocked = listOf(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.0.1",
            "192.168.1.1",
            "169.254.169.254",
            "100.64.0.1",
            "0.0.0.1",
            "192.0.0.1",
            "198.18.0.1",
            "240.0.0.1",
            "::1",
            "fc00::1",
            "fe80::1",
            "::ffff:127.0.0.1",
        )
        blocked.forEach { ip ->
            assertFalse(
                "Expected non-public IP to be blocked: $ip",
                isPublicIpAddress(InetAddress.getByName(ip)),
            )
        }

        // Also verify explicit 16-byte IPv4-mapped IPv6 byte array (::ffff:127.0.0.1)
        val ipv4MappedLoopbackBytes = byteArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0xFF.toByte(), 0xFF.toByte(),
            127, 0, 0, 1,
        )
        assertFalse(
            "16-byte IPv4-mapped loopback must be blocked",
            isPublicIpAddress(InetAddress.getByAddress(ipv4MappedLoopbackBytes)),
        )

        val allowed = listOf(
            "1.1.1.1",
            "8.8.8.8",
            "2606:4700:4700::1111",
        )
        allowed.forEach { ip ->
            assertTrue(
                "Expected public IP to be allowed: $ip",
                isPublicIpAddress(InetAddress.getByName(ip)),
            )
        }
    }

    @Test
    fun feedLinkPreviewResolver_rejectsHttpAndBoundedReaderCapsPayload() = runBlocking {
        val resolver = FeedLinkPreviewResolver(StaticConnectivityObserver(ConnectivityStatus.Online))
        assertNull(resolver.resolve("http://127.0.0.1/admin"))
        assertNull(resolver.resolve("http://example.com/poster.png"))
        assertNull(resolver.resolve("file:///etc/passwd"))

        val oversized = "A".repeat(300_000).toByteArray(Charsets.UTF_8)
        val bounded = readBoundedUtf8(ByteArrayInputStream(oversized), maxBytes = 1024)
        assertEquals(1024, bounded.length)
    }

    // -------------------------------------------------------------------------
    // 4. SanitizingMemoryBufferSink Redaction (Messages + Throwables)
    // -------------------------------------------------------------------------

    @Test
    fun sanitizingMemoryBufferSink_redactsAllSecretsAndSanitizesThrowablesWithoutRetainingRawObject() {
        val sink = SanitizingMemoryBufferSink(capacity = 20, minLogLevel = LogLevel.VERBOSE)

        val rawThrowable = SerializationException(
            """Unexpected JSON token at {"email":"alice@example.com","password":"MyPassword!","otp":"482910","recoveryCode":"REC-9988","challengeToken":"chg_secret_999","token":"42|bearer_secret_xyz"}"""
        )

        sink.log(
            LogPacket(
                timestamp = Instant.fromEpochMilliseconds(1000L),
                level = LogLevel.ERROR,
                tag = "[AUTH]",
                message = "Authorization: Bearer super_live_bearer_token_9999 X-API-Key: live_api_key_abc123 " +
                    "Cookie: kurozora_session=sess_secret_1; path=/ Set-Cookie: xsrf=xsrf_secret_2 " +
                    "https://api.kurozora.app/v1/auth?token=query_secret_tok&email=bob@kurozora.app",
                throwable = rawThrowable,
            )
        )

        val packet = sink.snapshot().single()
        assertNull("Raw Throwable must never be retained in LogPacket", packet.throwable)

        val text = packet.message
        val leakedValues = listOf(
            "super_live_bearer_token_9999",
            "live_api_key_abc123",
            "sess_secret_1",
            "xsrf_secret_2",
            "query_secret_tok",
            "bob@kurozora.app",
            "alice@example.com",
            "MyPassword!",
            "482910",
            "REC-9988",
            "chg_secret_999",
            "bearer_secret_xyz",
        )
        leakedValues.forEach { secret ->
            assertFalse("Secret leaked into sanitized log buffer: $secret", text.contains(secret))
        }
        assertTrue("Throwable class name should remain for debugging", text.contains("SerializationException"))
        assertEquals(1, sink.entries().size)
        assertNotNull(sink.entries().single().sanitizedThrowable)
    }

    // -------------------------------------------------------------------------
    // 5. ExternalLinkUtils & MainActivity Deep Link Route Security
    // -------------------------------------------------------------------------

    @Test
    fun externalLinkUtils_sanitizesWebUrlsAndRejectsDangerousSchemesAndUserInfo() {
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("javascript:alert(1)"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("JAVASCRIPT:void(0)"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("file:///etc/passwd"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("content://app.kurozora.provider/private"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("tel:+1234567890"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("data:text/html,<script>alert(1)</script>"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("https://kurozora.app@evil.com/phish"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("https://user:pass@evil.com"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl("https://kurozora.app/anime/1\r\nInjected: 1"))
        assertNull(ExternalLinkUtils.sanitizeExternalWebUrl(""))

        assertEquals(
            "https://kurozora.app/anime/1",
            ExternalLinkUtils.sanitizeExternalWebUrl("https://kurozora.app/anime/1"),
        )
        assertEquals(
            "http://example.com/watch?v=123",
            ExternalLinkUtils.sanitizeExternalWebUrl("http://example.com/watch?v=123"),
        )
        assertEquals(
            "https://kurozora.app/schedule",
            ExternalLinkUtils.sanitizeExternalWebUrl("kurozora.app/schedule"),
        )
    }

    @Test
    fun mainActivity_isTrustedInternalRoute_allowsSafeRoutesAndBlocksSensitiveOrMalformedRoutes() {
        assertTrue(MainActivity.isTrustedInternalRoute("/schedule"))
        assertTrue(MainActivity.isTrustedInternalRoute("/reminders"))
        assertTrue(MainActivity.isTrustedInternalRoute("/anime/1"))
        assertTrue(MainActivity.isTrustedInternalRoute("/episodes/42"))
        assertTrue(MainActivity.isTrustedInternalRoute("/feed/100"))
        assertTrue(MainActivity.isTrustedInternalRoute("/profile/1001"))

        assertFalse(MainActivity.isTrustedInternalRoute("/profile/settings"))
        assertFalse(MainActivity.isTrustedInternalRoute("/profile/settings/sessions"))
        assertFalse(MainActivity.isTrustedInternalRoute("/settings"))
        assertFalse(MainActivity.isTrustedInternalRoute("/sign-up/child"))
        assertFalse(MainActivity.isTrustedInternalRoute("/kurozora-plus"))
        assertFalse(MainActivity.isTrustedInternalRoute("/tip-jar"))
        assertFalse(MainActivity.isTrustedInternalRoute("/me"))
        assertFalse(MainActivity.isTrustedInternalRoute("/anime/1/edit"))
        assertFalse(MainActivity.isTrustedInternalRoute("https://evil.com"))
        assertFalse(MainActivity.isTrustedInternalRoute("//evil.com/anime/1"))
        assertFalse(MainActivity.isTrustedInternalRoute("/anime/1\r\n"))
    }

    // -------------------------------------------------------------------------
    // 6. Static Source Verification (No gtx Fallback, No Raw ACTION_VIEW, Release Console Logging Off)
    // -------------------------------------------------------------------------

    @Test
    fun staticSecurityAudit_verifiesGtxRemovalItemListHardeningAndConsoleLoggingGate() {
        val srcRoot = File("src/main/java").takeIf { it.exists() }
            ?: File("app/src/main/java")
        assertTrue("Expected production source directory at ${srcRoot.absolutePath}", srcRoot.exists())

        val gtxViolations = mutableListOf<String>()
        srcRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                if (text.contains("HttpTranslationFallbackBackend") ||
                    text.contains("translate.googleapis.com")
                ) {
                    gtxViolations += file.path
                }
            }
        assertEquals(
            "HttpTranslationFallbackBackend and translate.googleapis.com must be completely absent",
            emptyList<String>(),
            gtxViolations,
        )

        val itemListScreen = File(srcRoot, "app/kurozora/ui/screens/list/ItemListScreen.kt")
        assertTrue(itemListScreen.exists())
        assertFalse(
            "ItemListScreen.kt must not launch raw Intent(Intent.ACTION_VIEW",
            itemListScreen.readText().contains("Intent(Intent.ACTION_VIEW"),
        )

        val appModule = File(srcRoot, "app/kurozora/di/AppModule.kt")
        assertTrue(appModule.exists())
        val appModuleText = appModule.readText()
        assertTrue(
            "AppModule.kt must gate consoleLogging on BuildConfig.DEBUG",
            appModuleText.contains(".consoleLogging(BuildConfig.DEBUG)"),
        )
    }
}
