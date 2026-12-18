package app.kurozora.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.math.roundToInt

/**
 * Target crop aspect ratio and output dimensions for user profile media.
 */
enum class CropAspectPreset(
    val aspectRatio: Float,
    val isCircular: Boolean,
    val targetWidth: Int,
    val targetHeight: Int,
) {
    AVATAR(aspectRatio = 1f, isCircular = true, targetWidth = 800, targetHeight = 800),
    BANNER(aspectRatio = 3f, isCircular = false, targetWidth = 1500, targetHeight = 500),
}

data class CropRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
}

data class CropTransform(
    val zoom: Float,
    val panX: Float,
    val panY: Float,
)

data class PixelRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height
}

/**
 * Pure-JVM, deterministic crop geometry, centroid zoom/pan clamping, pixel mapping,
 * OOM-safe downsampling, and GIF header detection utilities.
 */
object CropMath {
    const val MAX_UPLOAD_BYTES = 1_950_000
    const val MAX_DECODE_DIMENSION = 2048
    const val MAX_ZOOM_MULTIPLIER = 5f

    /**
     * Computes a centered crop frame inside `[containerW] x [containerH]` respecting [aspectRatio]
     * and [marginFraction] on all sides.
     */
    fun computeCropRect(
        containerW: Float,
        containerH: Float,
        aspectRatio: Float,
        marginFraction: Float = 0.07f,
    ): CropRect {
        if (containerW <= 0f || containerH <= 0f || aspectRatio <= 0f) {
            return CropRect(0f, 0f, 0f, 0f)
        }
        val clampedMargin = marginFraction.coerceIn(0f, 0.45f)
        val availW = containerW * (1f - 2f * clampedMargin)
        val availH = containerH * (1f - 2f * clampedMargin)
        val cropW: Float
        val cropH: Float
        if (availW / availH > aspectRatio) {
            cropH = availH
            cropW = availH * aspectRatio
        } else {
            cropW = availW
            cropH = availW / aspectRatio
        }
        val left = (containerW - cropW) / 2f
        val top = (containerH - cropH) / 2f
        return CropRect(left = left, top = top, width = cropW, height = cropH)
    }

    /**
     * Computes the `ContentScale.Fit` base draw size `(drawW, drawH)` at `zoom = 1f`.
     */
    fun computeFitSize(
        containerW: Float,
        containerH: Float,
        imageW: Int,
        imageH: Int,
    ): Pair<Float, Float> {
        if (containerW <= 0f || containerH <= 0f || imageW <= 0 || imageH <= 0) {
            return 0f to 0f
        }
        val imgAspect = imageW.toFloat() / imageH.toFloat()
        val containerAspect = containerW / containerH
        return if (imgAspect > containerAspect) {
            containerW to (containerW / imgAspect)
        } else {
            (containerH * imgAspect) to containerH
        }
    }

    /**
     * Computes the minimum zoom required so the scaled image completely covers [cropRect]
     * along both axes (strict no-gap floor).
     */
    fun computeMinZoom(
        drawW: Float,
        drawH: Float,
        cropRect: CropRect,
    ): Float {
        if (drawW <= 0f || drawH <= 0f || cropRect.width <= 0f || cropRect.height <= 0f) {
            return 1f
        }
        return maxOf(cropRect.width / drawW, cropRect.height / drawH).coerceAtLeast(0.01f)
    }

    /**
     * Clamps `(panX, panY)` so the image edges never retreat inside [cropRect].
     */
    fun clampPan(
        panX: Float,
        panY: Float,
        containerW: Float,
        containerH: Float,
        drawW: Float,
        drawH: Float,
        zoom: Float,
        cropRect: CropRect,
    ): Pair<Float, Float> {
        val scaledW = drawW * zoom
        val scaledH = drawH * zoom
        val minPanX = cropRect.right - (containerW + scaledW) / 2f
        val maxPanX = cropRect.left - (containerW - scaledW) / 2f
        val minPanY = cropRect.bottom - (containerH + scaledH) / 2f
        val maxPanY = cropRect.top - (containerH - scaledH) / 2f
        val clampedX = if (minPanX <= maxPanX) {
            panX.coerceIn(minPanX, maxPanX)
        } else {
            (minPanX + maxPanX) / 2f
        }
        val clampedY = if (minPanY <= maxPanY) {
            panY.coerceIn(minPanY, maxPanY)
        } else {
            (minPanY + maxPanY) / 2f
        }
        return clampedX to clampedY
    }

    /**
     * Applies a pinch-zoom and pan delta anchored at `(centroidX, centroidY)` in container space,
     * clamping zoom to `[minZoom, minZoom * MAX_ZOOM_MULTIPLIER]` and pan strictly inside bounds.
     */
    fun applyCentroidTransform(
        oldZoom: Float,
        oldPanX: Float,
        oldPanY: Float,
        zoomChange: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        centroidX: Float,
        centroidY: Float,
        containerW: Float,
        containerH: Float,
        drawW: Float,
        drawH: Float,
        cropRect: CropRect,
    ): CropTransform {
        val minZoom = computeMinZoom(drawW, drawH, cropRect)
        val maxZoom = minZoom * MAX_ZOOM_MULTIPLIER
        val safeZoomChange = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
        val safeOldZoom = if (oldZoom.isFinite() && oldZoom > 0f) oldZoom else minZoom
        val newZoom = (safeOldZoom * safeZoomChange).coerceIn(minZoom, maxZoom)
        val ratio = if (safeOldZoom > 0f) newZoom / safeOldZoom else 1f
        val focalX = centroidX - containerW / 2f
        val focalY = centroidY - containerH / 2f
        val rawPanX = (oldPanX - focalX) * ratio + focalX + panDeltaX
        val rawPanY = (oldPanY - focalY) * ratio + focalY + panDeltaY
        val (clampedX, clampedY) = clampPan(
            panX = rawPanX,
            panY = rawPanY,
            containerW = containerW,
            containerH = containerH,
            drawW = drawW,
            drawH = drawH,
            zoom = newZoom,
            cropRect = cropRect,
        )
        return CropTransform(zoom = newZoom, panX = clampedX, panY = clampedY)
    }

    /**
     * Maps the on-screen [cropRect] back to exact, bounds-safe integer pixel coordinates in the
     * source bitmap. Width and height are rounded and clamped before left/top so `left + width <= bitmapW`
     * and `top + height <= bitmapH` always hold.
     */
    fun computeSourceCropPixelRect(
        bitmapW: Int,
        bitmapH: Int,
        containerW: Float,
        containerH: Float,
        drawW: Float,
        drawH: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        cropRect: CropRect,
    ): PixelRect {
        if (bitmapW <= 0 || bitmapH <= 0) return PixelRect(0, 0, 0, 0)
        val scaledW = drawW * zoom
        val scaledH = drawH * zoom
        if (scaledW <= 0f || scaledH <= 0f) return PixelRect(0, 0, bitmapW, bitmapH)

        val drawLeft = (containerW - scaledW) / 2f + panX
        val drawTop = (containerH - scaledH) / 2f + panY
        val pxPerScreenX = bitmapW.toFloat() / scaledW
        val pxPerScreenY = bitmapH.toFloat() / scaledH

        val w = (cropRect.width * pxPerScreenX).roundToInt().coerceIn(1, bitmapW)
        val h = (cropRect.height * pxPerScreenY).roundToInt().coerceIn(1, bitmapH)
        val left = ((cropRect.left - drawLeft) * pxPerScreenX).roundToInt().coerceIn(0, bitmapW - w)
        val top = ((cropRect.top - drawTop) * pxPerScreenY).roundToInt().coerceIn(0, bitmapH - h)
        return PixelRect(left = left, top = top, width = w, height = h)
    }

    /**
     * Computes a power-of-2 `BitmapFactory.Options.inSampleSize` guaranteeing neither decoded
     * dimension exceeds [maxDimension].
     */
    fun computeSampleSize(
        outWidth: Int,
        outHeight: Int,
        maxDimension: Int = MAX_DECODE_DIMENSION,
    ): Int {
        if (outWidth <= 0 || outHeight <= 0 || maxDimension <= 0) return 1
        var sample = 1
        while (outWidth / sample > maxDimension || outHeight / sample > maxDimension) {
            sample *= 2
        }
        return sample
    }

    /**
     * Returns `true` when [bytes] starts with the `GIF87a` or `GIF89a` magic header.
     */
    fun isGifHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 6) return false
        return bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()
    }
}

/**
 * Memory-safe Android image decoding, EXIF orientation normalization, cropping, JPEG compression,
 * camera capture URI creation, and bounded remote image download helpers.
 */
object ProfileImageProcessor {
    private const val CAMERA_CAPTURES_DIR = "camera_captures"
    private const val CROPPED_MEDIA_DIR = "cropped_media"
    private const val MAX_SOURCE_READ_BYTES = 25 * 1024 * 1024 // 25 MB safety cap
    private const val MAX_REMOTE_IMAGE_BYTES = 12 * 1024 * 1024 // 12 MB safety cap
    private const val MAX_REMOTE_REDIRECTS = 4
    private const val MAX_CACHED_CROPPED_FILES = 20
    private const val MAX_CACHED_CAMERA_FILES = 10
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private val JPEG_QUALITY_STEPS = listOf(90, 84, 78, 72, 64, 55, 45)

    data class LoadedCropSource(
        val bitmap: Bitmap,
        val isAnimatedGif: Boolean,
        val rawGifBytes: ByteArray?,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is LoadedCropSource) return false
            return bitmap == other.bitmap &&
                isAnimatedGif == other.isAnimatedGif &&
                rawGifBytes.contentEquals(other.rawGifBytes)
        }

        override fun hashCode(): Int {
            var result = bitmap.hashCode()
            result = 31 * result + isAnimatedGif.hashCode()
            result = 31 * result + (rawGifBytes?.contentHashCode() ?: 0)
            return result
        }
    }

    /**
     * Reads [uri] once into memory (capped at 25 MB), detects GIF headers, downsamples safely
     * via [CropMath.computeSampleSize], decodes as software `ARGB_8888`, and applies all 8 EXIF
     * orientations cleanly.
     */
    suspend fun decodeSourceFromUri(
        context: Context,
        uri: Uri,
        allowAnimatedGif: Boolean,
    ): LoadedCropSource? = withContext(Dispatchers.IO) {
        try {
            val rawBytes = readUriBytesBounded(context, uri, MAX_SOURCE_READ_BYTES)
                ?: return@withContext null
            if (rawBytes.isEmpty()) return@withContext null

            val isGif = CropMath.isGifHeader(rawBytes)
            val usableGifBytes = if (
                isGif &&
                allowAnimatedGif &&
                rawBytes.size <= CropMath.MAX_UPLOAD_BYTES
            ) {
                rawBytes
            } else {
                null
            }

            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOptions)
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return@withContext null
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = CropMath.computeSampleSize(
                    outWidth = boundsOptions.outWidth,
                    outHeight = boundsOptions.outHeight,
                )
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
                ?: return@withContext null

            val orientation = runCatching {
                ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }

            val softwareBitmap = ensureSoftwareArgb8888(oriented)
            if (softwareBitmap !== oriented && !oriented.isRecycled) {
                oriented.recycle()
            }

            LoadedCropSource(
                bitmap = softwareBitmap,
                isAnimatedGif = isGif,
                rawGifBytes = usableGifBytes,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Rotates [source] 90 degrees clockwise into a fresh software `ARGB_8888` bitmap.
     * Never recycles [source].
     */
    fun rotateBitmap90(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.height, source.width, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val matrix = Matrix().apply {
            postRotate(90f)
            postTranslate(source.height.toFloat(), 0f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return out
    }

    /**
     * Mirrors [source] horizontally into a fresh software `ARGB_8888` bitmap.
     * Never recycles [source].
     */
    fun flipBitmapHorizontal(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val matrix = Matrix().apply {
            postScale(-1f, 1f)
            postTranslate(source.width.toFloat(), 0f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return out
    }

    /**
     * Crops [pixelRect] from [source], alpha-flattens over [matteColor], scales to [preset]'s
     * target dimensions, and compresses to JPEG stepping down quality until the payload fits
     * within [CropMath.MAX_UPLOAD_BYTES]. Never recycles [source].
     */
    suspend fun cropAndCompressToJpeg(
        source: Bitmap,
        pixelRect: PixelRect,
        preset: CropAspectPreset,
        matteColor: Int = Color.rgb(30, 34, 48),
    ): ByteArray = withContext(Dispatchers.Default) {
        val srcW = pixelRect.width.coerceIn(1, source.width)
        val srcH = pixelRect.height.coerceIn(1, source.height)
        val srcLeft = pixelRect.left.coerceIn(0, (source.width - srcW).coerceAtLeast(0))
        val srcTop = pixelRect.top.coerceIn(0, (source.height - srcH).coerceAtLeast(0))

        val (outW, outH) = if (srcW >= preset.targetWidth / 2) {
            preset.targetWidth to preset.targetHeight
        } else {
            val w = srcW.coerceIn(1, preset.targetWidth)
            val h = (w / preset.aspectRatio).roundToInt().coerceIn(1, preset.targetHeight)
            w to h
        }

        val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(outBitmap)
            canvas.drawColor(matteColor)
            val srcRect = Rect(srcLeft, srcTop, srcLeft + srcW, srcTop + srcH)
            val dstRect = Rect(0, 0, outW, outH)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(source, srcRect, dstRect, paint)

            var bestBytes = ByteArray(0)
            for (quality in JPEG_QUALITY_STEPS) {
                val baos = ByteArrayOutputStream(64 * 1024)
                outBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                bestBytes = baos.toByteArray()
                if (bestBytes.size <= CropMath.MAX_UPLOAD_BYTES) {
                    return@withContext bestBytes
                }
            }
            bestBytes
        } finally {
            if (!outBitmap.isRecycled) {
                outBitmap.recycle()
            }
        }
    }

    /**
     * Allocates a FileProvider-backed temporary JPEG capture target under `cacheDir/camera_captures/`.
     */
    fun createCameraCaptureUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, CAMERA_CAPTURES_DIR).apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        pruneDirectory(dir, MAX_CACHED_CAMERA_FILES, keepFile = file)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to file
    }

    /**
     * Downloads a remote image over HTTPS (upgrading `http://` to `https://`), following up to
     * 4 redirects, verifying `2xx` status and an `image/` `Content-Type`, enforcing a 12 MB
     * streaming cap, and writing to `cacheDir/cropped_media/`.
     */
    suspend fun downloadRemoteImageToTempUri(
        context: Context,
        imageUrl: String,
    ): Pair<Uri, File>? = withContext(Dispatchers.IO) {
        val initialUrl = normalizeHttpsUrl(imageUrl) ?: return@withContext null
        var currentUrl = initialUrl
        var redirects = 0

        while (redirects <= MAX_REMOTE_REDIRECTS) {
            var connection: HttpURLConnection? = null
            var tempFile: File? = null
            try {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Kurozora-Android")
                    setRequestProperty("Accept", "image/*")
                }
                connection = conn
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                    if (location.isNullOrEmpty() || redirects >= MAX_REMOTE_REDIRECTS) {
                        return@withContext null
                    }
                    val resolvedRaw = runCatching { URI(currentUrl).resolve(location).toString() }.getOrNull()
                        ?: return@withContext null
                    currentUrl = normalizeHttpsUrl(resolvedRaw) ?: return@withContext null
                    redirects++
                    continue
                }

                if (code !in 200..299) return@withContext null

                val contentType = conn.contentType?.substringBefore(';')?.trim().orEmpty()
                if (!contentType.startsWith("image/", ignoreCase = true)) {
                    return@withContext null
                }

                val dir = File(context.cacheDir, CROPPED_MEDIA_DIR).apply { mkdirs() }
                val ext = when {
                    contentType.equals("image/gif", ignoreCase = true) -> "gif"
                    contentType.equals("image/png", ignoreCase = true) -> "png"
                    contentType.equals("image/webp", ignoreCase = true) -> "webp"
                    else -> "jpg"
                }
                val file = File(dir, "remote_${System.currentTimeMillis()}.$ext")
                tempFile = file

                val writtenOk = streamBoundedToFile(conn.inputStream, file, MAX_REMOTE_IMAGE_BYTES)
                if (!writtenOk || file.length() <= 0L) {
                    runCatching { file.delete() }
                    return@withContext null
                }

                pruneDirectory(dir, MAX_CACHED_CROPPED_FILES, keepFile = file)
                return@withContext Uri.fromFile(file) to file
            } catch (e: CancellationException) {
                runCatching { tempFile?.delete() }
                throw e
            } catch (_: Throwable) {
                runCatching { tempFile?.delete() }
                return@withContext null
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
        null
    }

    /**
     * Writes cropped preview bytes to `cacheDir/cropped_media/` and prunes old entries so
     * cache storage remains bounded.
     */
    fun saveLocalPreviewBytes(
        context: Context,
        bytes: ByteArray,
        prefix: String,
    ): File {
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "preview" }
        val dir = File(context.cacheDir, CROPPED_MEDIA_DIR).apply { mkdirs() }
        val file = File(dir, "${safePrefix}_${System.currentTimeMillis()}.jpg")
        file.writeBytes(bytes)
        pruneDirectory(dir, MAX_CACHED_CROPPED_FILES, keepFile = file)
        return file
    }

    private fun readUriBytesBounded(
        context: Context,
        uri: Uri,
        maxBytes: Int,
    ): ByteArray? {
        val stream: InputStream = runCatching {
            context.contentResolver.openInputStream(uri)
        }.getOrNull()
            ?: if (uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { path -> runCatching { File(path).inputStream() }.getOrNull() }
            } else {
                null
            }
            ?: return null

        return stream.use { input ->
            val output = ByteArrayOutputStream(64 * 1024)
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    private fun streamBoundedToFile(
        input: InputStream,
        destination: File,
        maxBytes: Int,
    ): Boolean {
        input.use { src ->
            FileOutputStream(destination).use { dst ->
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = src.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) return false
                    dst.write(buffer, 0, read)
                }
                dst.flush()
            }
        }
        return true
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun ensureSoftwareArgb8888(source: Bitmap): Bitmap {
        if (source.config == Bitmap.Config.ARGB_8888) return source
        return source.copy(Bitmap.Config.ARGB_8888, false) ?: source
    }

    private fun normalizeHttpsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            else -> null
        }
    }

    private fun pruneDirectory(dir: File, maxFiles: Int, keepFile: File) {
        val files = dir.listFiles()?.filter { it.isFile && it != keepFile } ?: return
        if (files.size < maxFiles) return
        val toDelete = files
            .sortedByDescending { it.lastModified() }
            .drop((maxFiles - 1).coerceAtLeast(0))
        toDelete.forEach { runCatching { it.delete() } }
    }
}
