package app.kurozora.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import app.kurozora.ui.BuildConfig
import coil3.SingletonImageLoader
import java.util.Locale

data class StorageStats(
    val availableBytes: Long,
    val totalBytes: Long,
    val usedFraction: Float,
)

/**
 * Pure JVM-testable human-readable byte size formatter.
 *
 * Examples:
 * - `0L` -> `"0 B"`
 * - `512L` -> `"512 B"`
 * - `840L * 1024L` -> `"840 KB"`
 * - `13_002_342L` -> `"12.4 MB"`
 * - `1_342_177_280L` -> `"1.25 GB"`
 */
fun formatByteSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    val tb = gb * 1024.0

    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> {
            val value = bytes / kb
            if (value >= 100.0 || value % 1.0 == 0.0) {
                String.format(locale, "%.0f KB", value)
            } else {
                String.format(locale, "%.1f KB", value)
            }
        }
        bytes < 1024L * 1024L * 1024L -> {
            String.format(locale, "%.1f MB", bytes / mb)
        }
        bytes < 1024L * 1024L * 1024L * 1024L -> {
            String.format(locale, "%.2f GB", bytes / gb)
        }
        else -> {
            String.format(locale, "%.2f TB", bytes / tb)
        }
    }
}

/**
 * Returns combined live Coil 3 disk + memory cache usage in bytes.
 */
fun calculateCoilCacheSizeBytes(context: Context): Long {
    return runCatching {
        val loader = SingletonImageLoader.get(context)
        val diskBytes = loader.diskCache?.size ?: 0L
        val memoryBytes = loader.memoryCache?.size ?: 0L
        (diskBytes + memoryBytes).coerceAtLeast(0L)
    }.getOrDefault(0L)
}

/**
 * Clears both Coil 3 disk and memory caches and returns the approximate number of bytes freed.
 */
fun clearCoilImageCache(context: Context): Long {
    return runCatching {
        val loader = SingletonImageLoader.get(context)
        val beforeBytes = ((loader.diskCache?.size ?: 0L) + (loader.memoryCache?.size ?: 0L)).coerceAtLeast(0L)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
        beforeBytes
    }.getOrDefault(0L)
}

/**
 * Reads device internal storage availability via [StatFs] on `context.filesDir`.
 */
fun readInternalStorageStats(context: Context): StorageStats {
    return runCatching {
        val statFs = StatFs(context.filesDir.path)
        val total = statFs.totalBytes.coerceAtLeast(0L)
        val available = statFs.availableBytes.coerceIn(0L, total)
        val usedFraction = if (total > 0L) {
            ((total - available).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        StorageStats(
            availableBytes = available,
            totalBytes = total,
            usedFraction = usedFraction,
        )
    }.getOrDefault(StorageStats(availableBytes = 0L, totalBytes = 0L, usedFraction = 0f))
}

/**
 * Opens Android's system notification settings screen for this application, falling back to
 * App Details if the device OEM does not handle [Settings.ACTION_APP_NOTIFICATION_SETTINGS].
 */
fun openAppNotificationSettings(context: Context): Boolean {
    val primary = runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    if (primary) return true

    return runCatching {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
        true
    }.getOrDefault(false)
}

/**
 * Builds a shareable/copyable device and app diagnostics summary.
 * Strictly excludes API keys, bearer tokens, emails, and any user credentials.
 */
fun buildDeviceDiagnosticsReport(
    context: Context,
    apiEndpoint: String,
    apiVersion: String? = null,
    useMock: Boolean = false,
): String {
    val packageName = runCatching { context.packageName }.getOrDefault(BuildConfig.APPLICATION_ID)
    val sanitizedEndpoint = apiEndpoint.trim().substringBefore("?")
    val storage = readInternalStorageStats(context)
    val cacheBytes = calculateCoilCacheSizeBytes(context)

    return buildString {
        appendLine("Kurozora Android Diagnostics")
        appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Package: $packageName")
        appendLine("Android OS: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("API Endpoint: $sanitizedEndpoint")
        if (!apiVersion.isNullOrBlank()) {
            appendLine("API Version: $apiVersion")
        }
        appendLine("Data Mode: ${if (useMock) "Mock" else "Live"}")
        appendLine("Image Cache: ${formatByteSize(cacheBytes)}")
        if (storage.totalBytes > 0L) {
            append("Storage: ${formatByteSize(storage.availableBytes)} available / ${formatByteSize(storage.totalBytes)} total")
        }
    }.trimEnd()
}
