package app.kurozora.ui.components.messages

import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.ui.screens.trailers.buildYouTubeThumbnailUrl
import app.kurozora.ui.screens.trailers.extractYouTubeVideoId
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val MAX_HTML_HEAD_BYTES = 65_536
private const val MAX_CACHE_ENTRIES = 200
private const val PREVIEW_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private val META_TAG_REGEX = Regex("""<meta\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val META_ATTR_REGEX = Regex(
    """([A-Za-z_:][A-Za-z0-9_.:-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
    RegexOption.DOT_MATCHES_ALL,
)
private val TITLE_TAG_REGEX = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val NUMERIC_DECIMAL_ENTITY_REGEX = Regex("""&#(\d+);""")
private val NUMERIC_HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""", RegexOption.IGNORE_CASE)
private val WHITESPACE_COLLAPSE_REGEX = Regex("""\s+""")

/**
 * Resolved rich attachment preview for a feed post URL.
 */
sealed interface FeedAttachment {
    data class Image(
        val url: String,
        val isGif: Boolean,
    ) : FeedAttachment

    data class Gif(
        val gifUrl: String,
        val sourceUrl: String,
        val providerName: String,
    ) : FeedAttachment

    data class YouTubeEmbed(
        val url: String,
        val videoId: String,
        val title: String?,
        val siteName: String = "YouTube",
        val thumbnailUrl: String,
    ) : FeedAttachment

    data class WebEmbed(
        val url: String,
        val siteName: String?,
        val title: String?,
        val description: String?,
        val imageUrl: String?,
        val accentColorHex: String?,
        val isLargeImage: Boolean,
    ) : FeedAttachment
}

/**
 * Parsed OpenGraph / Twitter Card / standard HTML `<head>` metadata.
 */
data class OpenGraphMetadata(
    val title: String?,
    val description: String?,
    val imageUrl: String?,
    val siteName: String?,
    val themeColorHex: String?,
    val twitterCard: String?,
)

/**
 * Decodes common named and numeric HTML character entities.
 */
internal fun decodeHtmlEntities(raw: String): String {
    if (!raw.contains('&')) return raw
    var result = raw
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#039;", "'")
        .replace("&#x27;", "'")
        .replace("&#X27;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")

    result = NUMERIC_DECIMAL_ENTITY_REGEX.replace(result) { match ->
        val codePoint = match.groupValues[1].toIntOrNull()
        if (codePoint != null && Character.isValidCodePoint(codePoint)) {
            String(Character.toChars(codePoint))
        } else {
            match.value
        }
    }
    result = NUMERIC_HEX_ENTITY_REGEX.replace(result) { match ->
        val codePoint = match.groupValues[1].toIntOrNull(16)
        if (codePoint != null && Character.isValidCodePoint(codePoint)) {
            String(Character.toChars(codePoint))
        } else {
            match.value
        }
    }
    return result
}

/**
 * Resolves relative image URLs (`//cdn...`, `/img.png`, `img.png`) against [baseUrl] on pure JVM.
 */
internal fun resolveRelativeUrl(rawUrl: String?, baseUrl: String): String? {
    val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val decoded = decodeHtmlEntities(trimmed).trim()
    if (decoded.isEmpty()) return null

    if (decoded.startsWith("http://", ignoreCase = true) ||
        decoded.startsWith("https://", ignoreCase = true)
    ) {
        return decoded
    }
    if (decoded.startsWith("//")) {
        val scheme = runCatching { URI(baseUrl).scheme }
            .getOrNull()
            ?.takeIf { it.equals("http", ignoreCase = true) || it.equals("https", ignoreCase = true) }
            ?: "https"
        return "$scheme:$decoded"
    }
    return runCatching {
        URI(baseUrl).resolve(decoded).toString()
    }.getOrNull()?.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }
}

private fun cleanMetaText(raw: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return decodeHtmlEntities(trimmed)
        .replace(WHITESPACE_COLLAPSE_REGEX, " ")
        .trim()
        .takeIf { it.isNotEmpty() }
}

/**
 * Pure JVM HTML metadata parser extracting OpenGraph, Twitter Card, `theme-color`, and `<title>` metadata.
 */
fun parseOpenGraphHtml(html: String, baseUrl: String): OpenGraphMetadata {
    if (html.isBlank()) {
        return OpenGraphMetadata(
            title = null,
            description = null,
            imageUrl = null,
            siteName = null,
            themeColorHex = null,
            twitterCard = null,
        )
    }

    val metaValues = LinkedHashMap<String, MutableList<String>>()
    for (tagMatch in META_TAG_REGEX.findAll(html)) {
        val tag = tagMatch.value
        val attrs = HashMap<String, String>()
        for (attrMatch in META_ATTR_REGEX.findAll(tag)) {
            val attrName = attrMatch.groupValues[1].lowercase()
            val attrValue = attrMatch.groupValues[2].ifEmpty {
                attrMatch.groupValues[3].ifEmpty { attrMatch.groupValues[4] }
            }
            if (attrName !in attrs) {
                attrs[attrName] = attrValue
            }
        }
        val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])
            ?.lowercase()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: continue
        val content = attrs["content"]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        metaValues.getOrPut(key) { mutableListOf() }.add(content)
    }

    fun firstMeta(vararg keys: String): String? {
        for (key in keys) {
            val value = metaValues[key]?.firstOrNull()?.takeIf { it.isNotBlank() }
            if (value != null) return value
        }
        return null
    }

    val titleTagFallback = TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1)
    val title = cleanMetaText(firstMeta("og:title", "twitter:title") ?: titleTagFallback)
    val description = cleanMetaText(firstMeta("og:description", "twitter:description", "description"))
    val rawImage = firstMeta("og:image", "og:image:secure_url", "twitter:image", "twitter:image:src")
    val imageUrl = resolveRelativeUrl(rawImage, baseUrl)
    val siteName = cleanMetaText(firstMeta("og:site_name", "application-name"))
    val themeColorHex = firstMeta("theme-color")?.trim()?.takeIf { it.isNotEmpty() }
    val twitterCard = firstMeta("twitter:card")?.trim()?.takeIf { it.isNotEmpty() }

    return OpenGraphMetadata(
        title = title,
        description = description,
        imageUrl = imageUrl,
        siteName = siteName,
        themeColorHex = themeColorHex,
        twitterCard = twitterCard,
    )
}

/**
 * Resolves feed message URLs into Discord-style rich attachments (Direct Images/GIFs, Tenor/Giphy
 * animated GIFs, YouTube video cards, and OpenGraph/Twitter Card website embeds).
 *
 * Uses a 200-entry LRU cache (including negative hits) and caps HTML reads at 64KB.
 */
class FeedLinkPreviewResolver(
    private val connectivityObserver: ConnectivityObserver,
    private val httpClient: HttpClient = createDefaultPreviewHttpClient(),
) {
    private class CacheEntry(val attachment: FeedAttachment?)

    private val cacheMutex = Mutex()
    private val cache = object : LinkedHashMap<String, CacheEntry>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    suspend fun resolve(url: String): FeedAttachment? {
        val normalizedUrl = url.trim()
        if (normalizedUrl.isEmpty()) return null

        // Check LRU cache first
        cacheMutex.withLock {
            cache[normalizedUrl]?.let { return it.attachment }
        }

        // 1. Direct image/GIF URL -> instant resolution with ZERO HTTP requests
        if (isDirectImageUrl(normalizedUrl)) {
            val directImage = FeedAttachment.Image(
                url = normalizedUrl,
                isGif = isAnimatedMediaUrl(normalizedUrl),
            )
            cacheMutex.withLock {
                cache[normalizedUrl] = CacheEntry(directImage)
            }
            return directImage
        }

        val isOnline = connectivityObserver.status.value !is ConnectivityStatus.Offline

        // 2. YouTube video embed -> instant thumbnail + optional 64KB HTML title fetch
        val videoId = if (normalizedUrl.startsWith("http://", ignoreCase = true) ||
            normalizedUrl.startsWith("https://", ignoreCase = true)
        ) {
            extractYouTubeVideoId(normalizedUrl)
        } else {
            null
        }
        if (videoId != null) {
            val ogTitle = if (isOnline) {
                fetchHtmlHeadCapped(normalizedUrl)
                    ?.let { html -> parseOpenGraphHtml(html, normalizedUrl).title }
            } else {
                null
            }
            val youtubeEmbed = FeedAttachment.YouTubeEmbed(
                url = normalizedUrl,
                videoId = videoId,
                title = ogTitle,
                siteName = "YouTube",
                thumbnailUrl = buildYouTubeThumbnailUrl(videoId),
            )
            // Cache when online (or when title was resolved); if offline, avoid pinning a titleless miss forever
            if (isOnline) {
                cacheMutex.withLock {
                    cache[normalizedUrl] = CacheEntry(youtubeEmbed)
                }
            }
            return youtubeEmbed
        }

        // 3. Offline guard — return null immediately without hanging or polluting cache
        if (!isOnline) {
            return null
        }

        // 4. Tenor / Giphy share page -> resolve animated GIF URL from OpenGraph/Twitter tags
        if (isGifSharePageUrl(normalizedUrl)) {
            val html = fetchHtmlHeadCapped(normalizedUrl)
            val og = html?.let { parseOpenGraphHtml(it, normalizedUrl) }
            val resolvedGif = og?.imageUrl?.let { imageUrl ->
                val host = hostOfUrl(normalizedUrl).orEmpty()
                val providerName = if (host.contains("tenor")) "Tenor" else "Giphy"
                FeedAttachment.Gif(
                    gifUrl = imageUrl,
                    sourceUrl = normalizedUrl,
                    providerName = providerName,
                )
            }
            cacheMutex.withLock {
                cache[normalizedUrl] = CacheEntry(resolvedGif)
            }
            return resolvedGif
        }

        // 5. General Website OpenGraph / Twitter Card embed
        val html = fetchHtmlHeadCapped(normalizedUrl)
        val og = html?.let { parseOpenGraphHtml(it, normalizedUrl) }
        val webEmbed = if (og != null &&
            (!og.title.isNullOrBlank() || !og.description.isNullOrBlank() || !og.imageUrl.isNullOrBlank())
        ) {
            FeedAttachment.WebEmbed(
                url = normalizedUrl,
                siteName = og.siteName ?: hostOfUrl(normalizedUrl)?.removePrefix("www."),
                title = og.title,
                description = og.description,
                imageUrl = og.imageUrl,
                accentColorHex = og.themeColorHex,
                isLargeImage = og.twitterCard.equals("summary_large_image", ignoreCase = true),
            )
        } else {
            null
        }

        cacheMutex.withLock {
            cache[normalizedUrl] = CacheEntry(webEmbed)
        }
        return webEmbed
    }

    /**
     * Streams at most [MAX_HTML_HEAD_BYTES] (64KB) from a `text/html` response and stops early
     * once `</head>` is encountered so giant pages never waste bandwidth.
     */
    private suspend fun fetchHtmlHeadCapped(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            httpClient.prepareGet(url) {
                header(HttpHeaders.Accept, "text/html,application/xhtml+xml;q=0.9,*/*;q=0.1")
                header(HttpHeaders.AcceptLanguage, "en-US,en;q=0.9")
                header(HttpHeaders.UserAgent, PREVIEW_USER_AGENT)
            }.execute { response ->
                if (!response.status.isSuccess()) return@execute null
                val contentType = response.contentType()?.toString()?.lowercase().orEmpty()
                if (!contentType.contains("text/html") && !contentType.contains("application/xhtml+xml")) {
                    return@execute null
                }

                val channel = response.bodyAsChannel()
                val output = ByteArrayOutputStream(8192)
                val chunk = ByteArray(4096)
                var totalRead = 0
                while (totalRead < MAX_HTML_HEAD_BYTES) {
                    val toRead = minOf(chunk.size, MAX_HTML_HEAD_BYTES - totalRead)
                    val read = channel.readAvailable(chunk, 0, toRead)
                    if (read <= 0) break
                    output.write(chunk, 0, read)
                    totalRead += read
                    val partial = output.toString(StandardCharsets.UTF_8.name())
                    if (partial.contains("</head>", ignoreCase = true)) {
                        return@execute partial
                    }
                }
                output.toString(StandardCharsets.UTF_8.name())
            }
        }.getOrNull()
    }

    companion object {
        fun createDefaultPreviewHttpClient(): HttpClient = HttpClient(OkHttp) {
            expectSuccess = false
            followRedirects = true
            engine {
                config {
                    connectTimeout(5, TimeUnit.SECONDS)
                    readTimeout(6, TimeUnit.SECONDS)
                    callTimeout(6, TimeUnit.SECONDS)
                    followRedirects(true)
                    followSslRedirects(true)
                }
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000L
                requestTimeoutMillis = 6_000L
                socketTimeoutMillis = 6_000L
            }
        }
    }
}
