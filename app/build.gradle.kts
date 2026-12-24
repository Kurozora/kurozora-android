import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val kurozoraApiKey: String = System.getenv("KUROZORA_API_KEY")
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_API_KEY", "").trim()

val kurozoraApiAppId: String = System.getenv("KUROZORA_API_APP_ID")
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_API_APP_ID", "").trim()

val kurozoraUseMock: Boolean = System.getenv("KUROZORA_USE_MOCK")
    ?.trim()
    ?.toBooleanStrictOrNull()
    ?: localProps.getProperty("KUROZORA_USE_MOCK")
        ?.trim()
        ?.toBooleanStrictOrNull()
    ?: kurozoraApiKey.isBlank()

val sentryDsn: String = System.getenv("SENTRY_DSN")
    ?.trim()
    ?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("SENTRY_DSN", "").trim()

val releaseStorePath: String = System.getenv("KUROZORA_KEYSTORE_PATH")?.trim()?.takeIf { it.isNotBlank() }
    ?: System.getenv("KUROZORA_STORE_FILE")?.trim()?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_KEYSTORE_PATH")?.trim()?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_STORE_FILE", "").trim()

val releaseStorePassword: String = System.getenv("KUROZORA_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: System.getenv("KUROZORA_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_STORE_PASSWORD", "")

val releaseKeyAlias: String = System.getenv("KUROZORA_KEY_ALIAS")?.trim()?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_KEY_ALIAS", "").trim()

val releaseKeyPassword: String = System.getenv("KUROZORA_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("KUROZORA_KEY_PASSWORD", "")

val releaseKeystoreFile: File? = releaseStorePath
    .takeIf { it.isNotBlank() }
    ?.let { path ->
        val candidate = File(path)
        if (candidate.isAbsolute) candidate else rootProject.file(path)
    }

configurations.all {
    resolutionStrategy {
        // Pin kotlinx-datetime 0.6.1 for binary compatibility with kurozorakit-android 1.3.0-SNAPSHOT
        force("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
    }
}

android {
    namespace = "app.kurozora.ui"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.kurozora.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "KUROZORA_API_KEY", "\"${kurozoraApiKey.replace("\"", "\\\"")}\"")
        buildConfigField("String", "KUROZORA_API_APP_ID", "\"${kurozoraApiAppId.replace("\"", "\\\"")}\"")
        buildConfigField("boolean", "USE_MOCK_KIT", kurozoraUseMock.toString())
        buildConfigField("String", "SENTRY_DSN", "\"${sentryDsn.replace("\"", "\\\"")}\"")
    }

    signingConfigs {
        create("release") {
            if (releaseKeystoreFile != null && releaseKeystoreFile.exists()) {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null && releaseSigning.storeFile!!.exists()) {
                signingConfig = releaseSigning
            }
        }
    }

    // Distribution channels: "play" ships Google Play Billing; "foss" (F-Droid) has no proprietary
    // billing code and shows purchases as unavailable. See docs/play-billing-plan.md.
    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("String", "DISTRIBUTION", "\"play\"")
        }
        create("foss") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION", "\"foss\"")
        }
    }
    androidResources {
        localeFilters += listOf("en", "tr", "ja", "es", "de", "fr", "ar")
        noCompress += listOf("webp", "png")
    }

    bundle {
        language {
            enableSplit = false
        }
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/io.netty.versions.properties"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(
        project.layout.projectDirectory.file("compose_compiler_config.conf")
    )
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // KurozoraKit SDK (resolved from mavenLocal / Maven Central)
    implementation("app.kurozora:kurozorakit:2.4.0") {
        exclude(group = "io.ktor", module = "ktor-client-cio")
    }
    implementation("io.ktor:ktor-client-okhttp:3.2.2")
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // Koin DI (matching kurozora-android)
    implementation("io.insert-koin:koin-android:3.5.6")
    implementation("io.insert-koin:koin-androidx-compose:3.5.6")

    // Coil 3 Image Loading (matching kurozora-android)
    implementation("io.coil-kt.coil3:coil-compose:3.4.0")
    implementation("io.coil-kt.coil3:coil-network-ktor3:3.4.0")
    implementation("io.coil-kt.coil3:coil-gif:3.4.0")

    // AndroidX Core & Lifecycle
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.activity:activity-compose:1.11.0")

    // Passkeys (Jetpack Credential Manager), Biometric App Lock, and 2FA QR generation
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("com.google.zxing:core:3.5.3")

    // Jetpack Compose 1.10.2 & Material 3 1.3.2
    implementation("androidx.compose.runtime:runtime:1.10.2")
    implementation("androidx.compose.ui:ui:1.10.2")
    implementation("androidx.compose.ui:ui-graphics:1.10.2")
    implementation("androidx.compose.ui:ui-tooling-preview:1.10.2")
    implementation("androidx.compose.foundation:foundation:1.10.2")
    implementation("androidx.compose.foundation:foundation-layout:1.10.2")
    implementation("androidx.compose.animation:animation:1.10.2")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.compose.material:material-icons-extended:1.7.6")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.9.1")

    // ML Kit On-Device Language Identification & Translation
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    // Background Work & Jetpack Glance Home Screen Widget
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")

    // Room Local Database (KurozoraLocal)
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    // Google Play Billing (play flavor only; never in the F-Droid build)
    "playImplementation"("com.android.billingclient:billing-ktx:9.2.1")
    // Crash Reporting (initialized conditionally when SENTRY_DSN is configured and user opted in)
    implementation("io.sentry:sentry-android:8.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling:1.10.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.10.2")
}

// ─── Real Android Launcher Icon Switcher (78 Official Kurozora App Icons) ───

val allAppIconSafeIds = listOf(
    // Default (6)
    "default",
    "kurozora_day",
    "kuro_chan",
    "kuro_chan_dark",
    "kuro_chan_tinted",
    "kurozora_night",
    // Anime (3)
    "monokuro",
    "tanjiro",
    "korosensei",
    // Apple (13)
    "6_colors",
    "6_colors_inverted",
    "ios_6",
    "ios_18",
    "kurozora_connect",
    "kurozora_connect_dark",
    "kurozora_connect_tinted",
    "kurozora_support",
    "kurozora_support_inverted",
    "kurozora_support_inverted_dark",
    "kurozora_support_inverted_dark_1",
    "kurozora_support_inverted_tinted_1",
    "kurozora_support_inverted_tinted_2",
    // Desserts (4)
    "cookiezora",
    "kuro_caramel",
    "kurolicious",
    "pink_lemonade",
    // Event (12)
    "eggatha",
    "eggstein",
    "hanabi",
    "john",
    "john_dark",
    "love_bug",
    "melting_kiss",
    "sweet_return",
    "white_of_crime",
    "meri_chri",
    "shio_suika",
    "touching_clouds",
    // Gems (11)
    "amber",
    "amber_dark",
    "amethyst",
    "amethyst_dark",
    "emerald",
    "emerald_dark",
    "onyx",
    "ruby",
    "ruby_dark",
    "sapphire",
    "sapphire_dark",
    // Nature (9)
    "eco",
    "fall",
    "flame",
    "sakura",
    "spring",
    "summer",
    "thunder",
    "wind",
    "winter",
    // Premium (8)
    "kurozora_blue",
    "kurozora_coral",
    "kurozora_dutch",
    "kurozora_green",
    "kurozora_orange",
    "kurozora_red",
    "kurozora_rose_gold",
    "kurozora_yellow",
    // Special Edition (9)
    "kurogram",
    "kuromorphism",
    "kuromorphism_dark",
    "kuromorphism_tinted",
    "kurozora_red_special",
    "kur_o_zora",
    "mini_kuroways",
    "monozora",
    "strikeout",
    // Trends (3)
    "kurozora_brat",
    "gen_z",
    "millennial",
)

val generatedAppIconResDir = layout.buildDirectory.dir("generated/appicon/res").get().asFile
val generatedAppIconManifestDir = layout.buildDirectory.dir("generated/appicon/manifest").get().asFile
val srcManifestFile = file("src/main/AndroidManifest.xml")

tasks.register("generateAppIconAliases") {
    description = "Generates adaptive launcher mipmaps and 78 <activity-alias> entries for real Android app icon switching"
    group = "kurozora"

    inputs.file(srcManifestFile)
    inputs.property("iconIds", allAppIconSafeIds.joinToString(","))
    outputs.dir(generatedAppIconResDir)
    outputs.dir(generatedAppIconManifestDir)

    doLast {
        generatedAppIconResDir.deleteRecursively()
        generatedAppIconManifestDir.deleteRecursively()

        val drawableDir = File(generatedAppIconResDir, "drawable").apply { mkdirs() }
        val mipmapV26Dir = File(generatedAppIconResDir, "mipmap-anydpi-v26").apply { mkdirs() }

        allAppIconSafeIds.forEach { safeId ->
            if (safeId == "default") {
                File(mipmapV26Dir, "ic_launcher_app_default.xml").writeText(
                    """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
"""
                )
            } else {
                File(drawableDir, "ic_launcher_fg_$safeId.xml").writeText(
                    """<?xml version="1.0" encoding="utf-8"?>
<inset xmlns:android="http://schemas.android.com/apk/res/android"
    android:drawable="@drawable/ic_app_$safeId"
    android:insetLeft="16%"
    android:insetTop="16%"
    android:insetRight="16%"
    android:insetBottom="16%" />
"""
                )
                File(mipmapV26Dir, "ic_launcher_app_$safeId.xml").writeText(
                    """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_fg_$safeId" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
"""
                )
            }
        }

        val aliasBlock = buildString {
            allAppIconSafeIds.forEach { safeId ->
                val isDefault = safeId == "default"
                appendLine(
                    """        <activity-alias
            android:name="app.kurozora.ui.LauncherAlias_$safeId"
            android:targetActivity="app.kurozora.ui.MainActivity"
            android:enabled="$isDefault"
            android:exported="true"
            android:icon="@mipmap/ic_launcher_app_$safeId"
            android:roundIcon="@mipmap/ic_launcher_app_$safeId">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>"""
                )
            }
        }

        val template = srcManifestFile.readText()
        val placeholder = "<!-- GENERATED_APP_ICON_ALIASES -->"
        if (!template.contains(placeholder)) {
            throw GradleException("Missing $placeholder placeholder in ${srcManifestFile.path}")
        }
        val destManifest = File(generatedAppIconManifestDir, "AndroidManifest.xml")
        destManifest.parentFile.mkdirs()
        destManifest.writeText(template.replace(placeholder, aliasBlock.trimEnd()))
    }
}

tasks.register("verifyReleaseConfig") {
    description = "Fails release builds if KUROZORA_API_KEY is missing or KUROZORA_USE_MOCK is enabled."
    group = "verification"
    doLast {
        if (kurozoraApiKey.isBlank()) {
            throw GradleException(
                "Release builds require a non-blank KUROZORA_API_KEY (set via env var KUROZORA_API_KEY or local.properties)."
            )
        }
        if (kurozoraUseMock) {
            throw GradleException(
                "Release builds cannot enable KUROZORA_USE_MOCK=true. Set KUROZORA_USE_MOCK=false for production builds."
            )
        }
    }
}

tasks.matching { it.name.contains("Release") && it.name.startsWith("pre") }.configureEach {
    dependsOn("verifyReleaseConfig")
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn("generateAppIconAliases")
}

android.sourceSets.getByName("main").apply {
    res.srcDir(generatedAppIconResDir)
    manifest.srcFile(File(generatedAppIconManifestDir, "AndroidManifest.xml"))
}
