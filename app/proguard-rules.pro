# ==============================================================================
# Kurozora Android (app.kurozora.ui) — R8 / ProGuard Release Rules
# ==============================================================================

# Preserve metadata required by kotlinx.serialization, reflection, and stack traces
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations
-keep class kotlin.Metadata { *; }

# ------------------------------------------------------------------------------
# 1. kotlinx.serialization — SDK models, enums, shared types, offline & widget models
# ------------------------------------------------------------------------------
-keep,includedescriptorclasses class kurozorakit.data.models.**$$serializer { *; }
-keepclassmembers class kurozorakit.data.models.** {
    *** Companion;
    public static final *** INSTANCE;
}
-keepclassmembers class kurozorakit.data.models.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kurozorakit.data.models.** { *; }

-keep,includedescriptorclasses class kurozorakit.data.enums.**$$serializer { *; }
-keepclassmembers enum kurozorakit.data.enums.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
-keepclassmembers class kurozorakit.data.enums.** {
    *** Companion;
}
-keepclassmembers class kurozorakit.data.enums.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kurozorakit.data.enums.** { *; }

-keep,includedescriptorclasses class kurozorakit.shared.**$$serializer { *; }
-keepclassmembers class kurozorakit.shared.** {
    *** Companion;
}
-keepclassmembers class kurozorakit.shared.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kurozorakit.shared.** { *; }

-keep class kurozorakit.api.AccountUser { *; }
-keep class kurozorakit.api.AccountUser$Companion { *; }
-keep,includedescriptorclasses class kurozorakit.api.AccountUser$$serializer { *; }

-keep class app.kurozora.core.offline.** { *; }
-keep class app.kurozora.core.offline.**$Companion { *; }
-keep,includedescriptorclasses class app.kurozora.core.offline.**$$serializer { *; }

-keep class app.kurozora.core.settings.PersistedThemeTokens { *; }
-keep class app.kurozora.core.settings.PersistedThemeTokens$Companion { *; }
-keep,includedescriptorclasses class app.kurozora.core.settings.PersistedThemeTokens$$serializer { *; }

-keep class app.kurozora.widget.** { *; }
-keep class app.kurozora.widget.**$Companion { *; }
-keep,includedescriptorclasses class app.kurozora.widget.**$$serializer { *; }

# Belt-and-suspenders keep for any other @Serializable type
-keepclassmembers class ** {
    @kotlinx.serialization.SerialName <fields>;
}
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    static *** Companion;
}
-keepclasseswithmembers class **$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class **$$serializer {
    *;
}

# ------------------------------------------------------------------------------
# 2. Ktor Client, OkHttp & Okio
# ------------------------------------------------------------------------------
-keep class * implements io.ktor.client.HttpClientEngineContainer { *; }
-keep class io.ktor.client.engine.okhttp.** { *; }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.**
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-dontwarn okio.**
-dontwarn okhttp3.**

# ------------------------------------------------------------------------------
# 3. Google ML Kit (On-Device Language ID & Translation)
# ------------------------------------------------------------------------------
-keepclasseswithmembernames class com.google.mlkit.** {
    native <methods>;
}
-dontwarn com.google.mlkit.**
-dontwarn javax.annotation.**

# ------------------------------------------------------------------------------
# 4. Coil 3 ServiceLoader Targets
# ------------------------------------------------------------------------------
-keep class * implements coil3.util.DecoderServiceLoaderTarget { *; }
-keep class * implements coil3.util.FetcherServiceLoaderTarget { *; }

# ------------------------------------------------------------------------------
# 5. WorkManager CoroutineWorker & Jetpack Glance AppWidget / ActionCallback
# ------------------------------------------------------------------------------
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class app.kurozora.core.notifications.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# ------------------------------------------------------------------------------
# 6. WebView @JavascriptInterface Bridge (YouTube IFrame Music Player)
# ------------------------------------------------------------------------------
-keep class app.kurozora.ui.components.KurozoraYtBridge { *; }
-keepclassmembers class app.kurozora.ui.components.InAppYouTubeMusicPlayer* {
    @android.webkit.JavascriptInterface <methods>;
}

# ------------------------------------------------------------------------------
# 7. Sentry Crash Reporting & App Enums
# ------------------------------------------------------------------------------
-keepattributes LineNumberTable,SourceFile
-dontwarn io.sentry.**
-keep class io.sentry.** { *; }
-keep class * implements io.sentry.Integration { *; }
# ------------------------------------------------------------------------------
# 8. Jetpack Credential Manager (Passkeys), AndroidX Biometric & ZXing QR
# ------------------------------------------------------------------------------
-keep class androidx.credentials.** { *; }
-keep class androidx.biometric.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn androidx.credentials.**
-dontwarn androidx.biometric.**
-dontwarn com.google.zxing.**

-keepclassmembers enum app.kurozora.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
