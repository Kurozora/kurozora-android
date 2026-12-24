package app.kurozora

import app.kurozora.core.config.AppConfig
import app.kurozora.ui.BuildConfig
import app.kurozora.ui.components.buildYouTubeMusicIframeHtml
import app.kurozora.ui.components.sanitizeYouTubeMusicVideoId
import app.kurozora.ui.screens.trailers.buildYouTubeEmbedHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class PhaseProd1BuildManifestLintTest {

    private fun findAppDir(): File =
        listOf(File("."), File("app")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun findMainDir(): File = File(findAppDir(), "src/main")

    @Test
    fun buildConfigAndAppConfig_useProductionApplicationIdAndIdentity() {
        assertEquals("app.kurozora.android", BuildConfig.APPLICATION_ID)
        assertNotNull(BuildConfig.SENTRY_DSN)

        val config = AppConfig()
        assertEquals("Kurozora", config.appName)
        assertEquals(BuildConfig.VERSION_NAME, config.appVersion)
        val expectedAppId = BuildConfig.KUROZORA_API_APP_ID.ifBlank { BuildConfig.APPLICATION_ID }
        assertEquals(expectedAppId, config.appId)
        assertTrue(config.appId.isNotBlank())
    }

    @Test
    fun germanStringsXml_hasNoInvalidFormatSpecifiersAndFormatsCleanly() {
        val deStringsFile = File(findMainDir(), "res/values-de/strings.xml")
        assertTrue("Missing ${deStringsFile.path}", deStringsFile.exists())

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val document = docBuilder.parse(deStringsFile)
        document.documentElement.normalize()

        val elementsByName = linkedMapOf<String, Element>()
        val stringNodes = document.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            val element = stringNodes.item(i) as Element
            elementsByName[element.getAttribute("name")] = element
        }

        val badge6m = elementsByName["plus_badge_6m"]
        val badge12m = elementsByName["plus_badge_12m"]
        assertNotNull("Missing plus_badge_6m in values-de/strings.xml", badge6m)
        assertNotNull("Missing plus_badge_12m in values-de/strings.xml", badge12m)

        listOf(badge6m!!, badge12m!!).forEach { elem ->
            val value = elem.textContent.orEmpty()
            assertFalse("Invalid '% s' format specifier found in ${elem.getAttribute("name")}: $value", value.contains("% s"))
            assertEquals("false", elem.getAttribute("formatted"))
            // Escaped percent check confirms no stray Java format conversion tokens remain
            val formatted = String.format(Locale.GERMANY, value.replace("%", "%%"))
            assertEquals(value, formatted)
        }

        val subscriberSince = elementsByName["badge_subscriber_desc_since"]?.textContent.orEmpty()
        assertFalse("Unexpected German typo 'seit dem' in badge_subscriber_desc_since", subscriberSince.contains("seit dem"))
        val formattedSince = String.format(Locale.GERMANY, subscriberSince, "18. April 2018")
        assertTrue(formattedSince.contains("18. April 2018"))
    }

    @Test
    fun inAppWebViewPlayers_enforceKeyRecreationHardeningAndStrictVideoIdValidation() {
        // Strict 11-char ID validation in YouTube Music player
        assertEquals("dQw4w9WgXcQ", sanitizeYouTubeMusicVideoId("dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", sanitizeYouTubeMusicVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("", sanitizeYouTubeMusicVideoId("short"))
        assertEquals("", sanitizeYouTubeMusicVideoId("waytoolongvideoid1234"))
        assertEquals("", sanitizeYouTubeMusicVideoId("dQw4w9WgXcQ';alert(1)//"))
        assertEquals("", buildYouTubeMusicIframeHtml("';alert(1)//"))
        assertTrue(buildYouTubeMusicIframeHtml("dQw4w9WgXcQ").contains("videoId: 'dQw4w9WgXcQ'"))

        // Strict 11-char ID validation in Trailer player
        assertEquals("", buildYouTubeEmbedHtml("not-a-valid-id"))
        assertEquals("", buildYouTubeEmbedHtml("dQw4w9WgXcQ\"><script>alert(1)</script>"))
        assertTrue(buildYouTubeEmbedHtml("dQw4w9WgXcQ").contains("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))

        val musicPlayerSource = File(findMainDir(), "java/app/kurozora/ui/components/InAppYouTubeMusicPlayer.kt").readText()
        assertTrue("InAppYouTubeMusicPlayer must wrap AndroidView in key(safeVideoId)", musicPlayerSource.contains("key(safeVideoId)"))
        assertTrue("InAppYouTubeMusicPlayer must disable file access", musicPlayerSource.contains("allowFileAccess = false"))
        assertTrue("InAppYouTubeMusicPlayer must disable content access", musicPlayerSource.contains("allowContentAccess = false"))
        assertTrue("InAppYouTubeMusicPlayer must disallow mixed content", musicPlayerSource.contains("WebSettings.MIXED_CONTENT_NEVER_ALLOW"))
        assertTrue("InAppYouTubeMusicPlayer must enforce https scheme", musicPlayerSource.contains("uri.scheme.equals(\"https\", ignoreCase = true)"))
        assertTrue("InAppYouTubeMusicPlayer must explicitly type KurozoraYtBridge for Lint", musicPlayerSource.contains("val bridge: KurozoraYtBridge ="))

        val trailerPlayerSource = File(findMainDir(), "java/app/kurozora/ui/screens/trailers/InAppTrailerPlayer.kt").readText()
        assertTrue("InAppTrailerPlayer must disable file access", trailerPlayerSource.contains("allowFileAccess = false"))
        assertTrue("InAppTrailerPlayer must disable content access", trailerPlayerSource.contains("allowContentAccess = false"))
        assertTrue("InAppTrailerPlayer must disallow mixed content", trailerPlayerSource.contains("WebSettings.MIXED_CONTENT_NEVER_ALLOW"))
        assertTrue("InAppTrailerPlayer must enforce https scheme", trailerPlayerSource.contains("uri.scheme.equals(\"https\", ignoreCase = true)"))
    }

    @Test
    fun androidManifestAndSecurityXmls_enforceProductionSecurityAndAppLinks() {
        val mainDir = findMainDir()
        val manifest = File(mainDir, "AndroidManifest.xml").readText()

        assertTrue(manifest.contains("xmlns:tools=\"http://schemas.android.com/tools\""))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE\" tools:node=\"remove\""))
        assertTrue(manifest.contains("<queries>"))
        assertTrue(manifest.contains("android.intent.action.VIEW"))
        assertTrue(manifest.contains("android.intent.action.SENDTO"))
        assertTrue(manifest.contains("android:scheme=\"mailto\""))
        assertTrue(manifest.contains("android:allowBackup=\"false\""))
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""))
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"false\""))
        assertTrue(manifest.contains("android:networkSecurityConfig=\"@xml/network_security_config\""))
        assertTrue(manifest.contains("android:label=\"@string/app_name\""))
        assertTrue(manifest.contains("android:enableOnBackInvokedCallback=\"true\""))
        assertTrue(manifest.contains("android:autoVerify=\"true\""))
        assertFalse("App Links must use https only (no cleartext http scheme)", manifest.contains("android:scheme=\"http\""))
        assertTrue(manifest.contains("<!-- GENERATED_APP_ICON_ALIASES -->"))

        val networkSecurity = File(mainDir, "res/xml/network_security_config.xml").readText()
        assertTrue(networkSecurity.contains("cleartextTrafficPermitted=\"false\""))

        val dataExtraction = File(mainDir, "res/xml/data_extraction_rules.xml").readText()
        assertTrue(dataExtraction.contains("kurozora_prefs.xml"))
        assertTrue(dataExtraction.contains("kurozora_auth_secure.xml"))
        assertTrue(dataExtraction.contains("offline_snapshots/"))
        assertTrue(dataExtraction.contains("kurozora_widget_snapshot.json"))

        val backupRules = File(mainDir, "res/xml/backup_rules.xml").readText()
        assertTrue(backupRules.contains("kurozora_prefs.xml"))
        assertTrue(backupRules.contains("kurozora_auth_secure.xml"))
        assertTrue(backupRules.contains("offline_snapshots/"))
        assertTrue(backupRules.contains("kurozora_widget_snapshot.json"))
    }

    @Test
    fun gradleBuildAndAppIconManager_supportReleaseGuardAndApplicationIdSplit() {
        val buildGradle = File(findAppDir(), "build.gradle.kts").readText()
        assertTrue(buildGradle.contains("applicationId = \"app.kurozora.android\""))
        assertTrue(buildGradle.contains("namespace = \"app.kurozora.ui\""))
        // Distribution flavors exist only to keep Google Play Billing out of the F-Droid build
        // (docs/play-billing-plan.md §11/1): exactly "play" and "foss", billing on play only.
        assertTrue("Distribution flavor dimension must be configured", buildGradle.contains("flavorDimensions += \"distribution\""))
        assertTrue(buildGradle.contains("create(\"play\")"))
        assertTrue(buildGradle.contains("create(\"foss\")"))
        assertFalse("Old direct-download flavor must not come back", buildGradle.contains("create(\"direct\")"))
        assertTrue("Billing Library must be play-only", buildGradle.contains("\"playImplementation\"(\"com.android.billingclient:billing-ktx:"))
        assertFalse("Billing Library must never be a plain implementation dependency", buildGradle.contains("    implementation(\"com.android.billingclient"))
        assertFalse("IS_PLAY_STORE_BUILD should not be configured", buildGradle.contains("IS_PLAY_STORE_BUILD"))
        assertTrue(buildGradle.contains("SENTRY_DSN"))
        assertTrue(buildGradle.contains("io.sentry:sentry-android:"))
        assertTrue(buildGradle.contains("verifyReleaseConfig"))
        assertTrue(buildGradle.contains("signingConfigs"))
        assertTrue(buildGradle.contains("bundle {"))
        assertTrue(buildGradle.contains("localeFilters += listOf(\"en\", \"tr\", \"ja\", \"es\", \"de\", \"fr\", \"ar\")"))
        assertTrue(buildGradle.contains("debugSymbolLevel = \"SYMBOL_TABLE\""))
        assertTrue(buildGradle.contains("JvmTarget.JVM_17"))
        assertFalse("Deprecated kotlinOptions block should be removed", buildGradle.contains("kotlinOptions {"))

        val monochromeOccurrences = Regex("<monochrome android:drawable=\"@mipmap/ic_launcher_monochrome\" />")
            .findAll(buildGradle)
            .count()
        assertTrue("Both default and custom generated adaptive icons must declare <monochrome>", monochromeOccurrences >= 2)

        val iconManager = File(findMainDir(), "java/app/kurozora/core/settings/AndroidAppIconManager.kt").readText()
        assertTrue("AndroidAppIconManager must use context.packageName for ComponentName", iconManager.contains("val pkg = context.packageName"))
    }
}
