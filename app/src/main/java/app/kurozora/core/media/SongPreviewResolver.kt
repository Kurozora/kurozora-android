package app.kurozora.core.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kurozorakit.data.models.song.Song
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

internal const val MAX_RESPONSE_BYTES = 256 * 1024 // 256 KB
private const val MAX_HTTPS_REDIRECTS = 3

internal fun readBoundedUtf8(input: InputStream, maxBytes: Int = MAX_RESPONSE_BYTES): String {
    input.use { stream ->
        val output = ByteArrayOutputStream(minOf(8192, maxBytes))
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val read = stream.read(buffer, 0, toRead)
            if (read <= 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return output.toString(Charsets.UTF_8.name())
    }
}

internal fun fetchHttpsTextBounded(
    initialUrl: String,
    connectTimeoutMs: Int,
    readTimeoutMs: Int,
    maxBytes: Int = MAX_RESPONSE_BYTES,
    maxRedirects: Int = MAX_HTTPS_REDIRECTS,
): String? {
    var currentUrl = initialUrl.trim()
    if (!currentUrl.startsWith("https://", ignoreCase = true)) return null

    var redirects = 0
    while (true) {
        var connection: HttpURLConnection? = null
        try {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Kurozora-Android/1.0")
            }
            connection = conn
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")?.trim()
                if (location.isNullOrEmpty() || redirects >= maxRedirects) {
                    return null
                }
                val resolved = runCatching { URI(currentUrl).resolve(location).toString() }.getOrNull()
                    ?: return null
                if (!resolved.startsWith("https://", ignoreCase = true)) {
                    return null
                }
                currentUrl = resolved
                redirects++
                continue
            }
            return if (code in 200..299) {
                readBoundedUtf8(conn.inputStream, maxBytes)
            } else {
                null
            }
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}

/**
 * Resolved zero-auth audio preview stream for a [Song].
 */
data class ResolvedSongPreview(
    val url: String,
    val sourceLabel: String,
    val durationHintMs: Long = 30_000L,
)

/**
 * Injectable HTTP text client so [SongPreviewResolver] can be 100% pure-JVM unit-tested
 * without real network sockets or Android dependencies.
 */
interface SongPreviewHttpClient {
    suspend fun getText(url: String): String?
}

/**
 * Production [SongPreviewHttpClient] built on standard [HttpURLConnection] (zero extra dependencies)
 * with bounded 6s connect / 8s read timeouts, UTF-8 decoding, and strict [CancellationException] propagation.
 */
class HttpUrlConnectionSongPreviewClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Int = 6_000,
    private val readTimeoutMs: Int = 8_000,
) : SongPreviewHttpClient {

    override suspend fun getText(url: String): String? = withContext(ioDispatcher) {
        try {
            fetchHttpsTextBounded(
                initialUrl = url,
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                maxBytes = MAX_RESPONSE_BYTES,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }
}

private val previewJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Pure JSON parser for Apple iTunes Lookup & Search payloads (`results[i].previewUrl`).
 * Uses `kotlinx.serialization.json.Json` (zero Android `org.json` dependency).
 */
fun parseItunesPreviewUrl(rawJson: String): String? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null
    val root = runCatching { previewJson.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
        ?: return null
    val results = root["results"] as? JsonArray ?: return null
    for (entry in results) {
        val obj = entry as? JsonObject ?: continue
        val url = (obj["previewUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (isValidHttpAudioUrl(url)) {
            return url
        }
    }
    return null
}

/**
 * Pure JSON parser for Deezer public track payloads (`preview`).
 * Uses `kotlinx.serialization.json.Json` (zero Android `org.json` dependency).
 */
fun parseDeezerPreviewUrl(rawJson: String): String? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null
    val root = runCatching { previewJson.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
        ?: return null
    val url = (root["preview"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    return url.takeIf(::isValidHttpAudioUrl)
}

/**
 * Pure JSON parser for Deezer public search payloads (`data[i].preview`).
 */
fun parseDeezerSearchPreviewUrl(rawJson: String): String? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null
    val root = runCatching { previewJson.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
        ?: return null
    val data = root["data"] as? JsonArray ?: return null
    for (entry in data) {
        val obj = entry as? JsonObject ?: continue
        val url = (obj["preview"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (isValidHttpAudioUrl(url)) {
            return url
        }
    }
    return null
}

private fun isValidHttpAudioUrl(url: String): Boolean {
    if (url.isBlank()) return false
    return url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}

/**
 * Zero-auth multi-tier song preview URL resolver with a 10-minute in-memory TTL cache
 * (keyed by [MusicPreviewSource] + [Song.id] so expiring Deezer HMAC preview links never go stale):
 *
 * - `AUTO`: iTunes Lookup -> Deezer Track -> iTunes Search -> Deezer Search.
 * - `APPLE_MUSIC`: iTunes Lookup -> iTunes Search -> Deezer Track -> Deezer Search.
 * - `DEEZER`: Deezer Track -> Deezer Search -> iTunes Lookup -> iTunes Search.
 *
 * Permanent misses are not cached so subsequent user retries can re-query cleanly.
 */
class SongPreviewResolver(
    private val httpClient: SongPreviewHttpClient = HttpUrlConnectionSongPreviewClient(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
) {

    private data class CacheEntry(
        val preview: ResolvedSongPreview,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun resolvePreview(
        song: Song,
        previewSource: MusicPreviewSource = MusicPreviewSource.AUTO,
    ): ResolvedSongPreview? = resolve(song, previewSource)

    suspend fun resolve(
        song: Song,
        previewSource: MusicPreviewSource = MusicPreviewSource.AUTO,
    ): ResolvedSongPreview? {
        val cacheKey = "${previewSource.key}:${cacheKeyFor(song)}"
        val now = clockMs()
        cache[cacheKey]?.let { entry ->
            if (now < entry.expiresAtMs) {
                return entry.preview
            } else {
                cache.remove(cacheKey, entry)
            }
        }

        val resolved = when (previewSource) {
            MusicPreviewSource.AUTO -> {
                resolveTier1ItunesLookup(song)
                    ?: resolveTier2Deezer(song)
                    ?: resolveTier3ItunesSearch(song)
                    ?: resolveTier4DeezerSearch(song)
            }
            MusicPreviewSource.APPLE_MUSIC -> {
                resolveTier1ItunesLookup(song)
                    ?: resolveTier3ItunesSearch(song)
                    ?: resolveTier2Deezer(song)
                    ?: resolveTier4DeezerSearch(song)
            }
            MusicPreviewSource.DEEZER -> {
                resolveTier2Deezer(song)
                    ?: resolveTier4DeezerSearch(song)
                    ?: resolveTier1ItunesLookup(song)
                    ?: resolveTier3ItunesSearch(song)
            }
        }

        if (resolved != null) {
            cache[cacheKey] = CacheEntry(
                preview = resolved,
                expiresAtMs = clockMs() + cacheTtlMs,
            )
        }
        return resolved
    }

    fun clearCache() {
        cache.clear()
    }

    private suspend fun resolveTier1ItunesLookup(song: Song): ResolvedSongPreview? {
        val amId = song.attributes.amID?.takeIf { it > 0L } ?: return null
        val defaultUrl = "https://itunes.apple.com/lookup?id=$amId"
        httpClient.getText(defaultUrl)?.let(::parseItunesPreviewUrl)?.let { previewUrl ->
            return ResolvedSongPreview(
                url = previewUrl,
                sourceLabel = LABEL_APPLE_MUSIC,
                durationHintMs = DEFAULT_PREVIEW_DURATION_MS,
            )
        }

        val jpUrl = "https://itunes.apple.com/lookup?id=$amId&country=JP"
        httpClient.getText(jpUrl)?.let(::parseItunesPreviewUrl)?.let { previewUrl ->
            return ResolvedSongPreview(
                url = previewUrl,
                sourceLabel = LABEL_APPLE_MUSIC,
                durationHintMs = DEFAULT_PREVIEW_DURATION_MS,
            )
        }
        return null
    }

    private suspend fun resolveTier2Deezer(song: Song): ResolvedSongPreview? {
        val deezerId = song.attributes.deezerID?.takeIf { it > 0L } ?: return null
        val url = "https://api.deezer.com/track/$deezerId"
        val previewUrl = httpClient.getText(url)?.let(::parseDeezerPreviewUrl) ?: return null
        return ResolvedSongPreview(
            url = previewUrl,
            sourceLabel = LABEL_DEEZER,
            durationHintMs = DEFAULT_PREVIEW_DURATION_MS,
        )
    }

    private suspend fun resolveTier3ItunesSearch(song: Song): ResolvedSongPreview? {
        val term = listOf(song.attributes.title.trim(), song.attributes.artist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (term.isBlank()) return null

        val encoded = runCatching { URLEncoder.encode(term, "UTF-8") }.getOrDefault(term)
        val defaultUrl = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=3"
        httpClient.getText(defaultUrl)?.let(::parseItunesPreviewUrl)?.let { previewUrl ->
            return ResolvedSongPreview(
                url = previewUrl,
                sourceLabel = LABEL_APPLE_MUSIC,
                durationHintMs = DEFAULT_PREVIEW_DURATION_MS,
            )
        }

        val jpUrl = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=3&country=JP"
        httpClient.getText(jpUrl)?.let(::parseItunesPreviewUrl)?.let { previewUrl ->
            return ResolvedSongPreview(
                url = previewUrl,
                sourceLabel = LABEL_APPLE_MUSIC,
                durationHintMs = DEFAULT_PREVIEW_DURATION_MS,
            )
        }
        return null
    }

    private suspend fun resolveTier4DeezerSearch(song: Song): ResolvedSongPreview? {
        val term = listOf(song.attributes.title.trim(), song.attributes.artist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (term.isBlank()) return null

        val encoded = runCatching { URLEncoder.encode(term, "UTF-8") }.getOrDefault(term)
        val searchUrl = "https://api.deezer.com/search?q=$encoded&limit=3"
        val previewUrl = httpClient.getText(searchUrl)?.let(::parseDeezerSearchPreviewUrl) ?: return null
        return ResolvedSongPreview(
            url = previewUrl,
            sourceLabel = LABEL_DEEZER,
            durationHintMs = DEFAULT_PREVIEW_DURATION_MS,
        )
    }

    private fun cacheKeyFor(song: Song): String =
        song.id.trim().ifBlank { "${song.attributes.title.trim()}|${song.attributes.artist.trim()}" }

    companion object {
        const val DEFAULT_CACHE_TTL_MS: Long = 10L * 60L * 1000L
        const val DEFAULT_PREVIEW_DURATION_MS: Long = 30_000L
        const val LABEL_APPLE_MUSIC: String = "Apple Music Preview"
        const val LABEL_DEEZER: String = "Deezer Preview"
    }
}
