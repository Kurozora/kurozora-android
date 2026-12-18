package app.kurozora.core.stickers

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.text.TextUtils
import java.io.FileNotFoundException

/**
 * Official WhatsApp Android third-party sticker pack [ContentProvider].
 *
 * Exposes the bundled Kuro-chan sticker pack (`assets/stickers/kurochan/`) to WhatsApp
 * (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`) under permission
 * `com.whatsapp.sticker.READ`.
 */
class StickerContentProvider : ContentProvider() {

    private lateinit var authority: String
    private lateinit var uriMatcher: UriMatcher

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        authority = "${ctx.packageName}$AUTHORITY_SUFFIX"
        uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, METADATA, METADATA_CODE)
            addURI(authority, "$METADATA/*", METADATA_CODE_FOR_SINGLE_PACK)
            addURI(authority, "$STICKERS/*", STICKERS_CODE)
            addURI(authority, "$STICKERS_ASSET/*/*", STICKERS_ASSET_CODE)
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        return when (uriMatcher.match(uri)) {
            METADATA_CODE -> buildPackListCursor(includeAll = true, requestedId = null)
            METADATA_CODE_FOR_SINGLE_PACK -> buildPackListCursor(includeAll = false, requestedId = uri.lastPathSegment)
            STICKERS_CODE -> buildStickersCursor(uri.lastPathSegment)
            else -> throw IllegalArgumentException("Unknown sticker URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (uriMatcher.match(uri) != STICKERS_ASSET_CODE) {
            throw FileNotFoundException("Unsupported asset URI: $uri")
        }
        val segments = uri.pathSegments
        if (segments.size != 3) {
            throw FileNotFoundException("Invalid sticker asset path: $uri")
        }
        val identifier = segments[1]
        val fileName = segments[2]
        if (identifier != KuroChanStickerCatalog.PACK_IDENTIFIER ||
            !KuroChanStickerCatalog.isAllowedAssetFileName(fileName)
        ) {
            throw FileNotFoundException("Sticker asset not found: $identifier/$fileName")
        }
        val assetManager = context?.assets ?: throw FileNotFoundException("Assets unavailable")
        return assetManager.openFd(KuroChanStickerCatalog.assetPathFor(fileName))
    }

    override fun getType(uri: Uri): String {
        return when (uriMatcher.match(uri)) {
            METADATA_CODE -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
            METADATA_CODE_FOR_SINGLE_PACK -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
            STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
            STICKERS_ASSET_CODE -> {
                if (uri.lastPathSegment == KuroChanStickerCatalog.TRAY_IMAGE_FILE) {
                    "image/png"
                } else {
                    "image/webp"
                }
            }
            else -> throw IllegalArgumentException("Unknown sticker URI: $uri")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("StickerContentProvider is read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("StickerContentProvider is read-only")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("StickerContentProvider is read-only")

    private fun buildPackListCursor(includeAll: Boolean, requestedId: String?): Cursor {
        val cursor = MatrixCursor(METADATA_COLUMNS)
        if (includeAll || requestedId == KuroChanStickerCatalog.PACK_IDENTIFIER) {
            cursor.newRow().apply {
                add(STICKER_PACK_IDENTIFIER_IN_QUERY, KuroChanStickerCatalog.PACK_IDENTIFIER)
                add(STICKER_PACK_NAME_IN_QUERY, KuroChanStickerCatalog.PACK_NAME)
                add(STICKER_PACK_PUBLISHER_IN_QUERY, KuroChanStickerCatalog.PUBLISHER)
                add(STICKER_PACK_ICON_IN_QUERY, KuroChanStickerCatalog.TRAY_IMAGE_FILE)
                add(ANDROID_APP_DOWNLOAD_LINK_IN_QUERY, KuroChanStickerCatalog.ANDROID_PLAY_STORE_LINK)
                add(IOS_APP_DOWNLOAD_LINK_IN_QUERY, KuroChanStickerCatalog.IOS_APP_STORE_LINK)
                add(PUBLISHER_EMAIL, KuroChanStickerCatalog.PUBLISHER_EMAIL)
                add(PUBLISHER_WEBSITE, KuroChanStickerCatalog.PUBLISHER_WEBSITE)
                add(PRIVACY_POLICY_WEBSITE, KuroChanStickerCatalog.PRIVACY_POLICY_WEBSITE)
                add(LICENSE_AGREEMENT_WEBSITE, KuroChanStickerCatalog.LICENSE_AGREEMENT_WEBSITE)
                add(IMAGE_DATA_VERSION, KuroChanStickerCatalog.IMAGE_DATA_VERSION)
                add(AVOID_CACHE, if (KuroChanStickerCatalog.AVOID_CACHE) 1 else 0)
                add(ANIMATED_STICKER_PACK, if (KuroChanStickerCatalog.ANIMATED_STICKER_PACK) 1 else 0)
            }
        }
        context?.contentResolver?.let { cursor.setNotificationUri(it, Uri.parse("content://$authority/$METADATA")) }
        return cursor
    }

    private fun buildStickersCursor(requestedId: String?): Cursor {
        val cursor = MatrixCursor(STICKER_COLUMNS)
        if (requestedId == KuroChanStickerCatalog.PACK_IDENTIFIER) {
            KuroChanStickerCatalog.stickers.forEach { sticker ->
                cursor.addRow(
                    arrayOf<Any>(
                        sticker.fileName,
                        TextUtils.join(",", sticker.emojis),
                    )
                )
            }
        }
        return cursor
    }

    companion object {
        const val AUTHORITY_SUFFIX = ".stickercontentprovider"

        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"

        private const val METADATA_CODE = 1
        private const val METADATA_CODE_FOR_SINGLE_PACK = 2
        private const val STICKERS_CODE = 3
        private const val STICKERS_ASSET_CODE = 4

        const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_store_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"

        private val METADATA_COLUMNS = arrayOf(
            STICKER_PACK_IDENTIFIER_IN_QUERY,
            STICKER_PACK_NAME_IN_QUERY,
            STICKER_PACK_PUBLISHER_IN_QUERY,
            STICKER_PACK_ICON_IN_QUERY,
            ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
            IOS_APP_DOWNLOAD_LINK_IN_QUERY,
            PUBLISHER_EMAIL,
            PUBLISHER_WEBSITE,
            PRIVACY_POLICY_WEBSITE,
            LICENSE_AGREEMENT_WEBSITE,
            IMAGE_DATA_VERSION,
            AVOID_CACHE,
            ANIMATED_STICKER_PACK,
        )

        private val STICKER_COLUMNS = arrayOf(
            STICKER_FILE_NAME_IN_QUERY,
            STICKER_FILE_EMOJI_IN_QUERY,
        )
    }
}
