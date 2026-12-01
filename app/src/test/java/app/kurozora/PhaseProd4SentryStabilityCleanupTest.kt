package app.kurozora

import app.kurozora.core.diagnostics.KurozoraSentry
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.screens.profile.settings.BoundedReadResult
import app.kurozora.ui.screens.profile.settings.MAX_IMAGE_UPLOAD_BYTES
import app.kurozora.ui.screens.profile.settings.MAX_IMPORT_FILE_BYTES
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.readBoundedBytes
import app.kurozora.ui.state.KurozoraAppState
import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.Message
import io.sentry.protocol.Request
import io.sentry.protocol.User
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Phase Prod-4 verification suite covering:
 * 1. Sentry initialization gate & PII/secret scrubbing (`KurozoraSentry`).
 * 2. Root-level `SettingsManager` crash reporting toggle persistence.
 * 3. Bounded file-upload / XML-import stream reader (`readBoundedBytes`).
 * 4. Process Death navigation stack restoration (`KurozoraAppState.restoreNavigationState`).
 * 5. `AndroidAppIconManager` pending launcher icon persistence across Process Death &
 *    one-shot suppression during external pickers / share sheets.
 * 6. Static source audit (0 `"External destination:"` stubs, ProGuard Sentry + enum rules,
 *    deleted dead files/drawables, 7-locale string parity).
 */
class PhaseProd4SentryStabilityCleanupTest {

    @After
    fun tearDown() {
        AndroidAppIconManager.resetForTesting()
    }

    private fun findAppDir(): File {
        val candidates = listOf(File("."), File("app"))
        return candidates.first { File(it, "src/main").isDirectory }
    }

    // -------------------------------------------------------------------------
    // 1. Sentry Initialization Gate & Sensitive Payload Scrubbing
    // -------------------------------------------------------------------------

    @Test
    fun sentryInitGate_requiresNonBlankDsnAndUserOptIn() {
        assertFalse(KurozoraSentry.shouldInitializeSentry(dsn = null, crashReportingEnabled = true))
        assertFalse(KurozoraSentry.shouldInitializeSentry(dsn = "", crashReportingEnabled = true))
        assertFalse(KurozoraSentry.shouldInitializeSentry(dsn = "   ", crashReportingEnabled = true))
        assertFalse(
            KurozoraSentry.shouldInitializeSentry(
                dsn = "https://public@o1.ingest.sentry.io/123",
                crashReportingEnabled = false,
            )
        )
        assertTrue(
            KurozoraSentry.shouldInitializeSentry(
                dsn = "https://public@o1.ingest.sentry.io/123",
                crashReportingEnabled = true,
            )
        )
    }

    @Test
    fun sentryScrubber_redactsAllSecretsAndPiiFromStringsEventsAndBreadcrumbs() {
        val raw = listOf(
            "Authorization: Bearer super_secret_jwt_token_999",
            "Bearer shorttok",
            "X-API-Key: kuro_live_key_12345",
            "Cookie: kz_session=abcdef; theme=dark",
            "Set-Cookie: kz_session=zyxwvu; HttpOnly",
            """{"password":"MyPassword!1","email":"luffy@onepiece.jp","otp":"654321","recoveryCode":"REC-9988","challengeToken":"chal_abc123"}""",
            "https://api.kurozora.app/v1/verify?token=query_secret_777&ok=1",
        ).joinToString("\n")

        val scrubbed = KurozoraSentry.scrubSensitiveString(raw)
        assertNotNull(scrubbed)
        val clean = scrubbed!!

        listOf(
            "super_secret_jwt_token_999",
            "shorttok",
            "kuro_live_key_12345",
            "kz_session=abcdef",
            "kz_session=zyxwvu",
            "MyPassword!1",
            "luffy@onepiece.jp",
            "654321",
            "REC-9988",
            "chal_abc123",
            "query_secret_777",
        ).forEach { secret ->
            assertFalse("Secret '$secret' leaked in scrubbed output: $clean", clean.contains(secret))
        }
        assertNull(KurozoraSentry.scrubSensitiveString(null))
        assertEquals("", KurozoraSentry.scrubSensitiveString(""))

        // Verify SentryEvent scrubbing removes User, cookies, sensitive headers/tags/extras/breadcrumbs
        val event = SentryEvent().apply {
            user = User().apply {
                id = "42"
                email = "zoro@onepiece.jp"
                username = "zoro"
            }
            message = Message().apply {
                formatted = "Auth failed for zoro@onepiece.jp with Bearer top_secret_bearer_token"
                message = "Auth failed with token=leak123"
            }
            request = Request().apply {
                url = "https://api.kurozora.app/v1/me?token=url_leak_999"
                queryString = "token=qs_leak_888"
                cookies = "session=cookie_leak_777"
                headers = mapOf(
                    "Authorization" to "Bearer header_leak_666",
                    "X-API-Key" to "api_leak_555",
                    "Accept" to "application/json",
                )
                data = """{"password":"body_password_444"}"""
            }
            setTag("auth_token", "tag_leak_333")
            setTag("screen", "Settings")
            setExtra("user_email", "extra@onepiece.jp")
            setExtra("note", "otp=999111")
            addBreadcrumb(
                Breadcrumb().apply {
                    message = "Navigated with challengeToken=bc_leak_222"
                    setData("password", "bc_pw_111")
                    setData("route", "/anime/1?token=bc_tok_000")
                }
            )
        }

        val sanitizedEvent = KurozoraSentry.scrubEvent(event)
        assertNull("event.user must be nulled", sanitizedEvent.user)
        assertNull("request.cookies must be nulled", sanitizedEvent.request?.cookies)
        assertEquals("[REDACTED]", sanitizedEvent.request?.headers?.get("Authorization"))
        assertEquals("[REDACTED]", sanitizedEvent.request?.headers?.get("X-API-Key"))
        assertEquals("application/json", sanitizedEvent.request?.headers?.get("Accept"))
        assertEquals("[REDACTED]", sanitizedEvent.getTag("auth_token"))
        assertEquals("Settings", sanitizedEvent.getTag("screen"))
        assertEquals("[REDACTED]", sanitizedEvent.getExtra("user_email"))
        assertFalse(sanitizedEvent.getExtra("note").toString().contains("999111"))
        assertFalse(sanitizedEvent.message?.formatted.orEmpty().contains("top_secret_bearer_token"))
        assertFalse(sanitizedEvent.message?.formatted.orEmpty().contains("zoro@onepiece.jp"))
        assertFalse(sanitizedEvent.request?.url.orEmpty().contains("url_leak_999"))
        assertFalse(sanitizedEvent.request?.queryString.orEmpty().contains("qs_leak_888"))
        assertFalse(sanitizedEvent.request?.data.toString().contains("body_password_444"))
        val scrubbedCrumb = sanitizedEvent.breadcrumbs!!.first()
        assertFalse(scrubbedCrumb.message.orEmpty().contains("bc_leak_222"))
        assertEquals("[REDACTED]", scrubbedCrumb.getData("password"))
        assertFalse(scrubbedCrumb.getData("route").toString().contains("bc_tok_000"))
    }

    // -------------------------------------------------------------------------
    // 2. SettingsManager Crash Reporting Toggle
    // -------------------------------------------------------------------------

    @Test
    fun settingsManager_crashReportingDefaultsFalseAndPersistsOptInAcrossScopes() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)

        assertFalse("Crash reporting must default to false (opt-in)", settingsManager.isCrashReportingEnabled())

        settingsManager.setCrashReportingEnabled(true)
        assertTrue("Crash reporting opt-in must persist", settingsManager.isCrashReportingEnabled())

        // Verify preference survives switching account scopes and cold recreation
        settingsManager.setActiveAccountId("user-42")
        assertTrue(settingsManager.isCrashReportingEnabled())

        val recreated = SettingsManager(store)
        assertTrue(recreated.isCrashReportingEnabled())

        recreated.setCrashReportingEnabled(false)
        assertFalse(recreated.isCrashReportingEnabled())

        val recreatedAfterOptOut = SettingsManager(store)
        assertFalse(recreatedAfterOptOut.isCrashReportingEnabled())

        // Verify search index contains Crash Reporting entry
        val index = buildSettingsSearchIndex(isAuthenticated = false)
        assertTrue(index.any { it.key == SettingsPrefKeys.ADVANCED_CRASH_REPORTING })
    }

    // -------------------------------------------------------------------------
    // 3. Bounded Stream Reader (readBoundedBytes)
    // -------------------------------------------------------------------------

    @Test
    fun readBoundedBytes_enforcesByteCapAndAbortsOversizedStreamsImmediately() {
        assertEquals(10L * 1024L * 1024L, MAX_IMAGE_UPLOAD_BYTES)
        assertEquals(25L * 1024L * 1024L, MAX_IMPORT_FILE_BYTES)

        val payload = "Hello Kurozora!".toByteArray()
        val underLimit = readBoundedBytes(ByteArrayInputStream(payload), maxBytes = 100L)
        assertTrue(underLimit is BoundedReadResult.Success)
        assertArrayEquals(payload, (underLimit as BoundedReadResult.Success).bytes)

        val exactLimit = readBoundedBytes(ByteArrayInputStream(payload), maxBytes = payload.size.toLong())
        assertTrue(exactLimit is BoundedReadResult.Success)
        assertArrayEquals(payload, (exactLimit as BoundedReadResult.Success).bytes)

        // Stream reporting 50 MB of data with a 16 KB cap must abort after reading <= 24 KB
        var bytesPulled = 0L
        val giantStream = object : InputStream() {
            private var remaining = 50L * 1024L * 1024L
            override fun read(): Int = if (remaining > 0) {
                remaining--
                bytesPulled++
                0x41
            } else {
                -1
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (remaining <= 0) return -1
                val chunk = minOf(len.toLong(), remaining).toInt()
                b.fill(0x41, off, off + chunk)
                remaining -= chunk
                bytesPulled += chunk
                return chunk
            }
        }
        val cap = 16L * 1024L
        val overLimit = readBoundedBytes(giantStream, maxBytes = cap)
        assertTrue(overLimit is BoundedReadResult.TooLarge)
        assertEquals(cap, (overLimit as BoundedReadResult.TooLarge).maxBytes)
        assertTrue(
            "Bounded reader must abort early without consuming entire 50MB stream (pulled=$bytesPulled)",
            bytesPulled <= cap + 8192L,
        )
    }

    // -------------------------------------------------------------------------
    // 4. Process Death Navigation Restoration
    // -------------------------------------------------------------------------

    @Test
    fun appState_restoresNavigationRouteAndBackStackCleanlyAfterProcessDeath() {
        val original = KurozoraAppState(initialAuthenticated = true)
        original.navigate("/anime/1")
        original.navigate("/seasons/10")
        original.navigate("/episodes/99")

        val savedRoute = original.currentRoute
        val savedHistory = original.navigationHistorySnapshot()
        assertEquals("/episodes/99", savedRoute)
        assertEquals(listOf("/", "/anime/1", "/seasons/10", "/episodes/99"), savedHistory)

        // Simulate fresh KurozoraAppState after Process Death
        val restored = KurozoraAppState(initialAuthenticated = true)
        assertEquals("/", restored.currentRoute)
        restored.restoreNavigationState(savedRoute, savedHistory)

        assertEquals("/episodes/99", restored.currentRoute)
        assertEquals(savedHistory, restored.navigationHistorySnapshot())
        assertTrue(restored.canNavigateBack())

        assertTrue(restored.navigateBack())
        assertEquals("/seasons/10", restored.currentRoute)
        assertTrue(restored.navigateBack())
        assertEquals("/anime/1", restored.currentRoute)
        assertTrue(restored.navigateBack())
        assertEquals("/", restored.currentRoute)
        assertFalse(restored.canNavigateBack())

        // Restoring history without leading root "/" automatically anchors root and deduplicates
        restored.restoreNavigationState("/charts", listOf("/anime/5", "/anime/5", "/charts"))
        assertEquals(listOf("/", "/anime/5", "/charts"), restored.navigationHistorySnapshot())
        assertEquals("/charts", restored.currentRoute)
    }

    // -------------------------------------------------------------------------
    // 5. AndroidAppIconManager Persistence & External Picker Suppression
    // -------------------------------------------------------------------------

    @Test
    fun appIconManager_persistsPendingIconAcrossProcessDeathAndSupportsSuppression() {
        val allIds = UiCatalogData.appIcons.map { it.id }
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)

        AndroidAppIconManager.attachPersistence(settingsManager, allIds)
        assertNull(AndroidAppIconManager.getPendingLauncherIconId())

        // Schedule pending launcher icon -> persisted into SettingsManager
        assertTrue(AndroidAppIconManager.scheduleLauncherIconChange("sakura", allIds))
        assertEquals("sakura", settingsManager.getPendingLauncherIconId())
        assertEquals("sakura", AndroidAppIconManager.getPendingLauncherIconId())

        // Simulate Process Death: wipe in-memory singleton state and re-attach with same KeyValueStore
        AndroidAppIconManager.resetForTesting()
        assertNull(AndroidAppIconManager.getPendingLauncherIconId())

        val recreatedSettings = SettingsManager(store)
        AndroidAppIconManager.attachPersistence(recreatedSettings, allIds)
        assertEquals("sakura", AndroidAppIconManager.getPendingLauncherIconId())
        assertTrue(AndroidAppIconManager.hasPendingLauncherIconChange())

        // Suppression prevents background apply during external picker / share sheet
        assertFalse(AndroidAppIconManager.isBackgroundApplySuppressed())
        AndroidAppIconManager.suppressNextBackgroundApply()
        assertTrue(AndroidAppIconManager.isBackgroundApplySuppressed())

        // Returning to Activity resumes and clears suppression while preserving pending icon
        AndroidAppIconManager.consumeSuppressionOnResume()
        assertFalse(AndroidAppIconManager.isBackgroundApplySuppressed())
        assertEquals("sakura", AndroidAppIconManager.getPendingLauncherIconId())

        // Clearing pending icon wipes both memory and SettingsManager
        AndroidAppIconManager.clearPendingLauncherIcon()
        assertNull(AndroidAppIconManager.getPendingLauncherIconId())
        assertNull(recreatedSettings.getPendingLauncherIconId())
    }

    // -------------------------------------------------------------------------
    // 6. Static Source Audit (Dead Code, ProGuard, Unused Drawables, i18n)
    // -------------------------------------------------------------------------

    @Test
    fun staticAudit_verifiesZeroExternalDestinationStubsProguardRulesDeletedAssetsAndLocales() {
        val appDir = findAppDir()
        val mainDir = File(appDir, "src/main")
        val javaRoot = File(mainDir, "java")

        // 1. ZERO "External destination:" stubs anywhere in app/src/main
        val offenders = javaRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("External destination:") }
            .map { it.relativeTo(javaRoot).path }
            .toList()
        assertTrue("Found dead 'External destination:' stubs in: $offenders", offenders.isEmpty())

        // 2. Sentry & enum keep rules exist in proguard-rules.pro
        val proguard = File(appDir, "proguard-rules.pro").readText()
        assertTrue(proguard.contains("-keepattributes LineNumberTable,SourceFile"))
        assertTrue(proguard.contains("-dontwarn io.sentry.**"))
        assertTrue(proguard.contains("-keep class io.sentry.** { *; }"))
        assertTrue(proguard.contains("-keep class * implements io.sentry.Integration { *; }"))
        assertTrue(proguard.contains("-keepclassmembers enum app.kurozora.**"))

        // 3. Deleted unused files & drawables are gone
        val deletedPaths = listOf(
            "java/app/kurozora/core/util/UiState.kt",
            "java/app/kurozora/ui/components/ItemList.kt",
            "res/drawable-nodpi/browse_schedule.jpg",
            "res/drawable-nodpi/kurozora_services.webp",
            "res/drawable-nodpi/star_bg_md.jpg",
            "res/drawable/ic_brand_mail.xml",
            "res/drawable/ic_brand_telegram.xml",
            "res/drawable/ic_brand_twitter.xml",
        )
        deletedPaths.forEach { rel ->
            assertFalse("Dead file/drawable must be deleted: $rel", File(mainDir, rel).exists())
        }
        val subScreens = File(javaRoot, "app/kurozora/ui/screens/profile/settings/SettingsSubScreens.kt").readText()
        assertFalse("BlockedAccountsDialog must be removed", subScreens.contains("fun BlockedAccountsDialog"))

        // 4. Key stability & wiring checks
        val manifest = File(mainDir, "AndroidManifest.xml").readText()
        assertTrue(
            "Sentry auto-init must be disabled in AndroidManifest.xml so blank DSN / opt-out cannot crash SentryInitProvider",
            manifest.contains("""android:name="io.sentry.auto-init"""") &&
                manifest.contains("""android:value="false""""),
        )
        val application = File(javaRoot, "app/kurozora/KurozoraApplication.kt").readText()
        assertTrue(application.contains("KurozoraSentry.initializeIfEnabled"))
        assertTrue(application.contains("AndroidAppIconManager.attachPersistence"))
        assertTrue(application.contains("AndroidAppIconManager.consumeSuppressionOnResume()"))
        assertTrue(application.contains("GlanceAppWidgetManager"))

        val audioPlayer = File(javaRoot, "app/kurozora/core/media/SongAudioPlayerManager.kt").readText()
        assertTrue(audioPlayer.contains("Dispatchers.IO.limitedParallelism(1)"))

        val mainScreen = File(javaRoot, "app/kurozora/ui/screens/main/MainScreen.kt").readText()
        assertTrue(mainScreen.contains("remember(baseConfiguration)"))
        assertTrue(mainScreen.contains("restoreNavigationState("))

        // 5. All 7 locales have the new Phase Prod-4 strings with matching placeholders
        val locales = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val requiredKeys = listOf(
            "settings_crash_reporting",
            "settings_crash_reporting_sub",
            "settings_file_too_large",
        )
        locales.forEach { dir ->
            val xml = File(mainDir, "res/$dir/strings.xml").readText()
            requiredKeys.forEach { key ->
                assertTrue("Missing $key in $dir/strings.xml", xml.contains("""name="$key""""))
            }
            val fileTooLargeLine = xml.lineSequence().first { it.contains("""name="settings_file_too_large"""") }
            assertTrue("Missing %1\$d placeholder in $dir/strings.xml", fileTooLargeLine.contains("%1\$d"))
        }
    }
}
