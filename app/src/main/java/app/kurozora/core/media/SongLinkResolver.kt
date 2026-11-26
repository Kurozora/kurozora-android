package app.kurozora.core.media

import app.kurozora.core.util.ExternalLinkUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kurozorakit.data.models.song.Song
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

private val songLinkJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Pure JVM-testable parser extracting `linksByPlatform.{platformKey}.url` from an Odesli
 * (`https://api.song.link/v1-alpha.1/links`) JSON payload.
 */
fun parseOdesliLinksByPlatform(rawJson: String): Map<String, String> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return emptyMap()
    val root = runCatching { songLinkJson.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
        ?: return emptyMap()
    val linksObj = root["linksByPlatform"] as? JsonObject ?: return emptyMap()
    val result = linkedMapOf<String, String>()
    for ((platform, element) in linksObj) {
        val entry = element as? JsonObject ?: continue
        val url = (entry["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
            result[platform] = url
        }
    }
    return result
}

/**
 * Optional, lazy, in-memory cached cross-platform track URL resolver powered by Odesli
 * (`https://api.song.link/v1-alpha.1/links`).
 *
 * Design guarantees:
 * - Zero network calls when the target service already has a direct ID on [Song.attributes].
 * - Zero network calls when no seed platform ID exists on [Song.attributes].
 * - Bounded 3.5s connect/read timeout with silent, immediate fallback to the official service
 *   search URL ([ExternalLinkUtils.buildSongServiceUrl]) on any network error, HTTP 429/410, or timeout.
 */
class SongLinkResolver(
    private val fetchJson: suspend (url: String) -> String? = ::defaultFetchOdesliJson,
) {
    private val cache = ConcurrentHashMap<String, Map<String, String>>()

    suspend fun resolveServiceUrl(
        song: Song,
        target: MusicStreamingService,
    ): String {
        val resolvedTarget = ExternalLinkUtils.resolvePreferredStreamingService(song, target)
        val fallbackUrl = ExternalLinkUtils.buildSongServiceUrl(song, resolvedTarget)

        // 1. Direct ID already available -> zero network calls.
        if (ExternalLinkUtils.hasDirectServiceId(song, resolvedTarget)) {
            return fallbackUrl
        }

        // 2. Build a seed URL from any available direct platform ID on the song.
        val seedUrl = buildSeedUrl(song) ?: return fallbackUrl
        val platformKey = odesliPlatformKey(resolvedTarget) ?: return fallbackUrl

        // 3. Check in-memory cache first.
        cache[seedUrl]?.let { cachedLinks ->
            return cachedLinks[platformKey] ?: fallbackUrl
        }

        // 4. Query Odesli lazily; catch all non-cancellation failures and fall back cleanly.
        val encodedSeed = runCatching { URLEncoder.encode(seedUrl, "UTF-8") }.getOrDefault(seedUrl)
        val requestUrl = "$ODESLI_ENDPOINT?url=$encodedSeed"
        val rawJson = try {
            fetchJson(requestUrl)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } ?: return fallbackUrl

        val parsed = parseOdesliLinksByPlatform(rawJson)
        if (parsed.isNotEmpty()) {
            cache[seedUrl] = parsed
        }
        return parsed[platformKey] ?: fallbackUrl
    }

    fun clearCache() {
        cache.clear()
    }

    internal fun buildSeedUrl(song: Song): String? {
        val attrs = song.attributes
        return when {
            (attrs.amID ?: 0L) > 0L -> "https://music.apple.com/song/${attrs.amID}"
            !attrs.spotifyID.isNullOrBlank() -> "https://open.spotify.com/track/${attrs.spotifyID}"
            (attrs.deezerID ?: 0L) > 0L -> "https://www.deezer.com/track/${attrs.deezerID}"
            !attrs.youtubeID.isNullOrBlank() -> "https://www.youtube.com/watch?v=${attrs.youtubeID}"
            !attrs.amazonID.isNullOrBlank() -> "https://music.amazon.com/tracks/${attrs.amazonID}"
            else -> null
        }
    }

    companion object {
        const val ODESLI_ENDPOINT: String = "https://api.song.link/v1-alpha.1/links"
        private const val TIMEOUT_MS: Int = 3_500

        val shared: SongLinkResolver by lazy { SongLinkResolver() }

        fun odesliPlatformKey(service: MusicStreamingService): String? = when (service) {
            MusicStreamingService.APPLE_MUSIC -> "appleMusic"
            MusicStreamingService.SPOTIFY -> "spotify"
            MusicStreamingService.YOUTUBE_MUSIC -> "youtubeMusic"
            MusicStreamingService.YOUTUBE -> "youtube"
            MusicStreamingService.DEEZER -> "deezer"
            MusicStreamingService.AMAZON_MUSIC -> "amazonMusic"
            MusicStreamingService.AUTO -> null
        }

        suspend fun defaultFetchOdesliJson(
            url: String,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        ): String? = withContext(ioDispatcher) {
            var connection: HttpURLConnection? = null
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "Kurozora-Android/1.0")
                }
                connection = conn
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    null
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
    }
}
