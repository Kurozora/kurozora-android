package app.kurozora.core.media

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.components.media.MediaLightboxHelpers
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Coil-backed image save & share helpers for [app.kurozora.ui.components.media.KurozoraMediaLightbox].
 *
 * Reuses Coil 3's disk cache (preserving original PNG/WebP/GIF/JPEG bytes without re-encoding
 * whenever available) and shares actual image files via `FileProvider` (matching Mihon/Tachiyomi).
 */
object MediaImageActions {

    private const val MAX_IMAGE_BYTES = 25L * 1024L * 1024L
    private const val SHARED_MEDIA_DIR = "shared_media"
    private const val GALLERY_FOLDER = "Pictures/Kurozora"

    private data class ResolvedImagePayload(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String,
    )

    /**
     * Saves [imageUrl] to the device gallery (`Pictures/Kurozora`) using scoped MediaStore on API 29+
     * and safe MediaStore / external pictures fallback on API 26–28.
     *
     * Returns the saved location label on success.
     */
    suspend fun saveImageToGallery(
        context: Context,
        imageUrl: String,
        suggestedTitle: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = resolveImageBytes(context, imageUrl)
            val fileName = MediaLightboxHelpers.buildSafeFileName(
                suggestedTitle = suggestedTitle,
                extension = payload.extension,
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val relativePath = "${Environment.DIRECTORY_PICTURES}/Kurozora"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, payload.mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.bytes)
                        out.flush()
                    } ?: throw IllegalStateException("Could not open MediaStore stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                GALLERY_FOLDER
            } else {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.TITLE, suggestedTitle?.take(40) ?: "Kurozora")
                    put(MediaStore.Images.Media.MIME_TYPE, payload.mimeType)
                }
                val insertedUri = runCatching {
                    resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                }.getOrNull()

                if (insertedUri != null) {
                    resolver.openOutputStream(insertedUri)?.use { out ->
                        out.write(payload.bytes)
                        out.flush()
                    } ?: throw IllegalStateException("Could not open MediaStore output stream")
                    GALLERY_FOLDER
                } else {
                    val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.cacheDir
                    val targetDir = File(baseDir, "Kurozora").apply { mkdirs() }
                    val targetFile = File(targetDir, fileName)
                    FileOutputStream(targetFile).use { it.write(payload.bytes) }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        arrayOf(payload.mimeType),
                        null,
                    )
                    GALLERY_FOLDER
                }
            }
        }
    }

    /**
     * Resolves [imageUrl] into `cacheDir/shared_media/` and opens the Android share sheet
     * with a `FileProvider` `content://` URI (image MIME type, `FLAG_GRANT_READ_URI_PERMISSION`).
     */
    suspend fun shareImage(
        context: Context,
        imageUrl: String,
        title: String?,
    ): Result<Unit> = runCatching {
        val shareFileAndMime = withContext(Dispatchers.IO) {
            val payload = resolveImageBytes(context, imageUrl)
            val shareDir = File(context.cacheDir, SHARED_MEDIA_DIR).apply { mkdirs() }
            // Keep cache tidy by pruning old temporary shared images (> 6 files)
            shareDir.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(6)
                ?.forEach { runCatching { it.delete() } }

            val fileName = MediaLightboxHelpers.buildSafeFileName(
                suggestedTitle = title,
                extension = payload.extension,
            )
            val targetFile = File(shareDir, fileName)
            FileOutputStream(targetFile).use { out ->
                out.write(payload.bytes)
                out.flush()
            }
            targetFile to payload.mimeType
        }

        val (file, mimeType) = shareFileAndMime
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )

        withContext(Dispatchers.Main) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (!title.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_SUBJECT, title)
                }
                clipData = ClipData.newRawUri(title ?: "Kurozora", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, title?.takeIf { it.isNotBlank() }).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AndroidAppIconManager.suppressNextBackgroundApply()
            context.startActivity(chooser)
        }
    }

    private suspend fun resolveImageBytes(
        context: Context,
        rawUrl: String,
    ): ResolvedImagePayload {
        val sanitizedUrl = ExternalLinkUtils.sanitizeExternalWebUrl(rawUrl)
            ?: throw IllegalArgumentException("Invalid image URL")

        val imageLoader = SingletonImageLoader.get(context)

        // 1. Try reading directly from Coil's disk cache (zero network, preserves original encoding/GIF)
        readFromDiskCache(imageLoader, sanitizedUrl)?.let { return it }

        // 2. Fetch at Size.ORIGINAL through Coil (populates disk cache & handles Ktor/headers)
        val request = ImageRequest.Builder(context)
            .data(sanitizedUrl)
            .size(Size.ORIGINAL)
            .build()
        val result = imageLoader.execute(request)

        // 3. Re-check disk cache after Coil fetch to preserve original compressed bytes
        readFromDiskCache(imageLoader, sanitizedUrl)?.let { return it }

        // 4. Fallback: encode decoded Bitmap from Coil SuccessResult
        val success = result as? SuccessResult
            ?: throw IllegalStateException("Unable to load image")
        val bitmap = success.image.toBitmap()
        val hasAlpha = bitmap.hasAlpha()
        val format = if (hasAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val mime = if (hasAlpha) "image/png" else "image/jpeg"
        val ext = if (hasAlpha) "png" else "jpg"
        val out = ByteArrayOutputStream()
        bitmap.compress(format, 95, out)
        val bytes = out.toByteArray()
        if (bytes.isEmpty()) throw IllegalStateException("Empty image payload")
        if (bytes.size.toLong() > MAX_IMAGE_BYTES) throw IllegalStateException("Image too large")
        return ResolvedImagePayload(bytes = bytes, mimeType = mime, extension = ext)
    }

    private fun readFromDiskCache(
        imageLoader: coil3.ImageLoader,
        url: String,
    ): ResolvedImagePayload? {
        val diskCache = imageLoader.diskCache ?: return null
        return diskCache.openSnapshot(url)?.use { snapshot ->
            val file = snapshot.data.toFile()
            if (!file.exists() || file.length() <= 0L || file.length() > MAX_IMAGE_BYTES) {
                return@use null
            }
            val bytes = file.readBytes()
            if (bytes.isEmpty()) return@use null
            val mimeType = MediaLightboxHelpers.sniffImageMimeType(bytes, url)
            val ext = MediaLightboxHelpers.extensionForMimeType(mimeType, url)
            ResolvedImagePayload(bytes = bytes, mimeType = mimeType, extension = ext)
        }
    }
}
