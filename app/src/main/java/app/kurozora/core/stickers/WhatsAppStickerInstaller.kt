package app.kurozora.core.stickers

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.ui.model.StickerItem
import java.io.File

/**
 * Android-native WhatsApp sticker pack installer & general sticker share helper.
 *
 * Uses WhatsApp's official `ENABLE_STICKER_PACK` intent + whitelist check provider
 * supporting both WhatsApp Consumer (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`).
 */
object WhatsAppStickerInstaller {

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"
    const val EXTRA_VALIDATION_ERROR = "validation_error"

    const val CONSUMER_WHATSAPP_PACKAGE = "com.whatsapp"
    const val SMB_WHATSAPP_PACKAGE = "com.whatsapp.w4b"

    private const val WHITELIST_PROVIDER_SUFFIX = ".provider.sticker_whitelist_check"
    private const val WHITELIST_PATH = "is_whitelisted"
    private const val QUERY_PARAM_AUTHORITY = "authority"
    private const val QUERY_PARAM_IDENTIFIER = "identifier"

    fun authorityFor(context: Context): String =
        "${context.packageName}${StickerContentProvider.AUTHORITY_SUFFIX}"

    fun isWhatsAppInstalled(context: Context): Boolean =
        isPackageInstalled(context, CONSUMER_WHATSAPP_PACKAGE) ||
            isPackageInstalled(context, SMB_WHATSAPP_PACKAGE)

    fun isWhitelistedInAnyWhatsApp(context: Context): Boolean {
        val consumer = isPackageInstalled(context, CONSUMER_WHATSAPP_PACKAGE) &&
            isWhitelistedInPackage(context, CONSUMER_WHATSAPP_PACKAGE)
        val business = isPackageInstalled(context, SMB_WHATSAPP_PACKAGE) &&
            isWhitelistedInPackage(context, SMB_WHATSAPP_PACKAGE)
        return consumer || business
    }

    /**
     * Builds the `ENABLE_STICKER_PACK` intent.
     * Returns `null` if neither WhatsApp nor WhatsApp Business is installed.
     */
    fun buildAddStickerPackIntent(context: Context): Intent? {
        val consumerInstalled = isPackageInstalled(context, CONSUMER_WHATSAPP_PACKAGE)
        val businessInstalled = isPackageInstalled(context, SMB_WHATSAPP_PACKAGE)
        if (!consumerInstalled && !businessInstalled) return null

        val intent = Intent(ACTION_ENABLE_STICKER_PACK).apply {
            putExtra(EXTRA_STICKER_PACK_ID, KuroChanStickerCatalog.PACK_IDENTIFIER)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, authorityFor(context))
            putExtra(EXTRA_STICKER_PACK_NAME, KuroChanStickerCatalog.PACK_NAME)
        }

        // If only one WhatsApp flavor is installed, target it directly; otherwise let Android show chooser.
        when {
            consumerInstalled && !businessInstalled -> intent.setPackage(CONSUMER_WHATSAPP_PACKAGE)
            businessInstalled && !consumerInstalled -> intent.setPackage(SMB_WHATSAPP_PACKAGE)
        }

        return intent
    }

    /**
     * Copies the selected bundled WebP sticker to `cacheDir/shared_stickers/` and launches
     * the system share sheet so users can share Kuro-chan stickers to any messaging app.
     */
    fun shareSticker(context: Context, sticker: StickerItem, chooserTitle: String): Boolean {
        if (!KuroChanStickerCatalog.isAllowedAssetFileName(sticker.fileName)) return false
        return runCatching {
            val outDir = File(context.cacheDir, "shared_stickers").apply { mkdirs() }
            val outFile = File(outDir, "kurochan_${sticker.fileName}")
            context.assets.open(KuroChanStickerCatalog.assetPathFor(sticker.fileName)).use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/webp"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AndroidAppIconManager.suppressNextBackgroundApply()
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun isWhitelistedInPackage(context: Context, whatsappPackage: String): Boolean {
        val providerAuthority = "$whatsappPackage$WHITELIST_PROVIDER_SUFFIX"
        val pm = context.packageManager
        val providerInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveContentProvider(providerAuthority, PackageManager.ComponentInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(providerAuthority, 0)
            }
        }.getOrNull() ?: return false
        if (!providerInfo.enabled) return false

        val queryUri = Uri.Builder()
            .scheme("content")
            .authority(providerAuthority)
            .appendPath(WHITELIST_PATH)
            .appendQueryParameter(QUERY_PARAM_AUTHORITY, authorityFor(context))
            .appendQueryParameter(QUERY_PARAM_IDENTIFIER, KuroChanStickerCatalog.PACK_IDENTIFIER)
            .build()

        return runCatching {
            context.contentResolver.query(queryUri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) == 1 else false
            } ?: false
        }.getOrDefault(false)
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            appInfo.enabled
        }.getOrDefault(false)
    }
}
