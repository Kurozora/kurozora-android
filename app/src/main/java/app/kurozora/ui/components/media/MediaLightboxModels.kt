package app.kurozora.ui.components.media

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import java.util.Locale

/**
 * Single image entry presented inside [KurozoraMediaLightbox].
 */
@Immutable
data class MediaLightboxItem(
    val url: String,
    val title: String? = null,
    val subtitle: String? = null,
)

/**
 * Active lightbox state stored on [app.kurozora.ui.state.KurozoraAppState].
 */
@Immutable
data class MediaLightboxState(
    val items: List<MediaLightboxItem>,
    val initialIndex: Int = 0,
)

/**
 * Pure-JVM helpers for building deduplicated lightbox galleries, computing fitted image bounds,
 * clamping pan offsets to the visible image area, and generating safe filenames.
 */
object MediaLightboxHelpers {

    /**
     * Filters blank URLs, deduplicates identical URLs while preserving order, and maps [preferredUrl]
     * (or [preferredIndex]) to a valid `initialIndex`. Returns `null` when no valid URL remains.
     */
    fun buildState(
        candidates: List<MediaLightboxItem>,
        preferredUrl: String? = null,
        preferredIndex: Int = 0,
    ): MediaLightboxState? {
        val seen = LinkedHashSet<String>()
        val valid = buildList {
            for (item in candidates) {
                val trimmedUrl = item.url.trim()
                if (trimmedUrl.isBlank()) continue
                if (seen.add(trimmedUrl)) {
                    add(
                        item.copy(
                            url = trimmedUrl,
                            title = item.title?.trim()?.takeIf { it.isNotEmpty() },
                            subtitle = item.subtitle?.trim()?.takeIf { it.isNotEmpty() },
                        )
                    )
                }
            }
        }
        if (valid.isEmpty()) return null
        val targetUrl = preferredUrl?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedIndex = if (targetUrl != null) {
            valid.indexOfFirst { it.url == targetUrl }.takeIf { it >= 0 }
                ?: preferredIndex.coerceIn(0, valid.lastIndex)
        } else {
            preferredIndex.coerceIn(0, valid.lastIndex)
        }
        return MediaLightboxState(items = valid, initialIndex = resolvedIndex)
    }

    /**
     * Computes the rendered width and height of an image with [imageWidth] x [imageHeight]
     * scaled with `ContentScale.Fit` inside a container of [containerWidth] x [containerHeight].
     */
    fun computeFittedImageSize(
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): Size {
        if (containerWidth <= 0f || containerHeight <= 0f) return Size.Zero
        if (imageWidth <= 0f || imageHeight <= 0f) {
            return Size(containerWidth, containerHeight)
        }
        val scale = minOf(containerWidth / imageWidth, containerHeight / imageHeight)
        return Size(
            width = (imageWidth * scale).coerceAtLeast(0f),
            height = (imageHeight * scale).coerceAtLeast(0f),
        )
    }

    /**
     * Clamps [rawOffset] so that the zoomed image (`fittedImageSize * scale`) cannot be panned
     * past the edges of [containerSize] into empty black space.
     */
    fun clampPanOffset(
        rawOffset: Offset,
        scale: Float,
        containerSize: Size,
        fittedImageSize: Size,
    ): Offset {
        if (scale <= 1.01f || containerSize.width <= 0f || containerSize.height <= 0f) {
            return Offset.Zero
        }
        val baseWidth = if (fittedImageSize.width > 0f) fittedImageSize.width else containerSize.width
        val baseHeight = if (fittedImageSize.height > 0f) fittedImageSize.height else containerSize.height

        val scaledWidth = baseWidth * scale
        val scaledHeight = baseHeight * scale

        val maxX = ((scaledWidth - containerSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((scaledHeight - containerSize.height) / 2f).coerceAtLeast(0f)

        return Offset(
            x = rawOffset.x.coerceIn(-maxX, maxX),
            y = rawOffset.y.coerceIn(-maxY, maxY),
        )
    }

    /**
     * Infers a MIME type from a URL path extension when headers/sniffing are unavailable.
     */
    fun inferMimeTypeFromUrl(url: String): String {
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return when {
            cleanPath.endsWith(".png") -> "image/png"
            cleanPath.endsWith(".webp") -> "image/webp"
            cleanPath.endsWith(".gif") -> "image/gif"
            cleanPath.endsWith(".avif") -> "image/avif"
            cleanPath.endsWith(".bmp") -> "image/bmp"
            cleanPath.endsWith(".jpg") || cleanPath.endsWith(".jpeg") -> "image/jpeg"
            else -> "image/jpeg"
        }
    }

    /**
     * Derives a clean file extension (without leading dot) from a MIME type or fallback URL.
     */
    fun extensionForMimeType(mimeType: String?, fallbackUrl: String): String {
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)
        return when (cleanMime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/avif" -> "avif"
            "image/bmp" -> "bmp"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> when (inferMimeTypeFromUrl(fallbackUrl)) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                "image/avif" -> "avif"
                "image/bmp" -> "bmp"
                else -> "jpg"
            }
        }
    }

    /**
     * Sniffs common image magic bytes to determine the exact MIME type of raw image bytes.
     */
    fun sniffImageMimeType(headerBytes: ByteArray, fallbackUrl: String): String {
        if (headerBytes.size >= 8 &&
            headerBytes[0] == 0x89.toByte() &&
            headerBytes[1] == 0x50.toByte() &&
            headerBytes[2] == 0x4E.toByte() &&
            headerBytes[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (headerBytes.size >= 3 &&
            headerBytes[0] == 0xFF.toByte() &&
            headerBytes[1] == 0xD8.toByte() &&
            headerBytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        if (headerBytes.size >= 6 &&
            headerBytes[0] == 'G'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte() &&
            headerBytes[3] == '8'.code.toByte()
        ) {
            return "image/gif"
        }
        if (headerBytes.size >= 12 &&
            headerBytes[0] == 'R'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte() &&
            headerBytes[3] == 'F'.code.toByte() &&
            headerBytes[8] == 'W'.code.toByte() &&
            headerBytes[9] == 'E'.code.toByte() &&
            headerBytes[10] == 'B'.code.toByte() &&
            headerBytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        return inferMimeTypeFromUrl(fallbackUrl)
    }

    /**
     * Produces a filesystem-safe image filename (`<sanitized_base>_<timestamp>.<ext>`).
     */
    fun buildSafeFileName(
        suggestedTitle: String?,
        extension: String,
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val safeBase = suggestedTitle
            ?.replace(Regex("""[^A-Za-z0-9_\-]"""), "_")
            ?.replace(Regex("""_+"""), "_")
            ?.trim('_')
            ?.take(40)
            ?.takeIf { it.isNotBlank() }
            ?: "kurozora_media"
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "jpg" }
        return "${safeBase}_$timestampMs.$cleanExt"
    }
}
