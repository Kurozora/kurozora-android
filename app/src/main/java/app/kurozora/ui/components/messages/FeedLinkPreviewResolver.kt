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
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val MAX_HTML_HEAD_BYTES = 65_536
private const val MAX_CACHE_ENTRIES = 200
private const val MAX_PREVIEW_REDIRECTS = 3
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
 * Pure JVM-testable SSRF guard returning `true` ONLY for globally routable public IPv4/IPv6
 * addresses. Rejects loopback, link-local (cloud metadata `169.254.169.254`), RFC1918 private,
 * CGNAT (`100.64.0.0/10`), benchmarking (`198.18.0.0/15`), reserved (`0.0.0.0/8`, `192.0.0.0/24`,
 * `240.0.0.0/4`), multicast, IPv6 ULA (`fc00::/7`), and IPv4-mapped IPv6 (`::ffff:x.x.x.x`).
 */
fun isPublicIpAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress ||
        address.isLoopbackAddress ||
        address.isLinkLocalAddress ||
        address.isSiteLocalAddress ||
        address.isMulticastAddress
    ) {
        return false
    }
    val raw = address.address
    return when (raw.size) {
        4 -> isPublicIpv4Bytes(
            b0 = raw[0].toInt() and 0xFF,
            b1 = raw[1].toInt() and 0xFF,
            b2 = raw[2].toInt() and 0xFF,
            b3 = raw[3].toInt() and 0xFF,
        )
        16 -> {
            val b = IntArray(16) { raw[it].toInt() and 0xFF }
            // IPv6 Unique Local Address (fc00::/7)
            if ((b[0] and 0xFE) == 0xFC) return false
            // IPv6 Link-Local (fe80::/10) and deprecated Site-Local (fec0::/10)
            if (b[0] == 0xFE && ((b[1] and 0xC0) == 0x80 || (b[1] and 0xC0) == 0xC0)) return false
            // IPv6 Multicast (ff00::/8)
            if (b[0] == 0xFF) return false
            // IPv4-mapped IPv6 (::ffff:x.x.x.x)
            val isIpv4Mapped = (0..9).all { b[it] == 0 } && b[10] == 0xFF && b[11] == 0xFF
            if (isIpv4Mapped) {
                return isPublicIpv4Bytes(b[12], b[13], b[14], b[15])
            }
            // IPv4-compatible IPv6 (::x.x.x.x)
            val isIpv4Compatible = (0..11).all { b[it] == 0 }
            if (isIpv4Compatible) {
                return isPublicIpv4Bytes(b[12], b[13], b[14], b[15])
            }
            // NAT64 well-known prefix (64:ff9b::/96)
            val isNat64 = b[0] == 0x00 && b[1] == 0x64 && b[2] == 0xFF && b[3] == 0x9B &&
                (4..11).all { b[it] == 0 }
            if (isNat64) {
                return isPublicIpv4Bytes(b[12], b[13], b[14], b[15])
            }
            true
        }
        else -> false
    }
}

private fun isPublicIpv4Bytes(b0: Int, b1: Int, b2: Int, @Suppress("UNUSED_PARAMETER") b3: Int): Boolean {
    if (b0 == 0) return false // 0.0.0.0/8 ("this network")
    if (b0 == 10) return false // 10.0.0.0/8 (RFC1918)
    if (b0 == 100 && (b1 and 0xC0) == 64) return false // 100.64.0.0/10 (CGNAT)
    if (b0 == 127) return false // 127.0.0.0/8 (loopback)
    if (b0 == 169 && b1 == 254) return false // 169.254.0.0/16 (link-local / cloud metadata)
    if (b0 == 172 && b1 in 16..31) return false // 172.16.0.0/12 (RFC1918)
    if (b0 == 192 && b1 == 0 && b2 == 0) return false // 192.0.0.0/24 (IETF protocol assignments)
    if (b0 == 192 && b1 == 0 && b2 == 2) return false // 192.0.2.0/24 (TEST-NET-1)
    if (b0 == 192 && b1 == 168) return false // 192.168.0.0/16 (RFC1918)
    if (b0 == 198 && (b1 == 18 || b1 == 19)) return false // 198.18.0.0/15 (benchmarking)
    if (b0 == 198 && b1 == 51 && b2 == 100) return false // 198.51.100.0/24 (TEST-NET-2)
    if (b0 == 203 && b1 == 0 && b2 == 113) return false // 203.0.113.0/24 (TEST-NET-3)
    if (b0 >= 224) return false // 224.0.0.0/4 (multicast) & 240.0.0.0/4 (reserved/broadcast)
    return true
}

/**
 * Custom OkHttp [Dns] blocking any hostname that resolves to a non-public IP address.
 */
internal class SafePublicDns(
    private val delegate: Dns = Dns.SYSTEM,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        if (addresses.isEmpty() || addresses.any { !isPublicIpAddress(it) }) {
            throw UnknownHostException("Blocked non-public address")
        }
        return addresses
    }
}

/**
 * Enforces HTTPS-only requests and caps redirects to [maxRedirects] hops, validating HTTPS on
 * every redirect hop while relying on [SafePublicDns] to block private/loopback targets.
 */
internal class HttpsSafeRedirectInterceptor(
    private val maxRedirects: Int = MAX_PREVIEW_REDIRECTS,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var currentRequest = chain.request()
        if (!currentRequest.url.scheme.equals("https", ignoreCase = true)) {
            throw IOException("Blocked non-HTTPS preview URL")
        }
        var redirects = 0
        while (true) {
            val response = chain.proceed(currentRequest)
            if (!response.isRedirect) {
                return response
            }
            val location = response.header("Location")?.trim()
            if (location.isNullOrEmpty()) {
                return response
            }
            if (redirects >= maxRedirects) {
                response.close()
                throw IOException("Exceeded maximum preview redirects ($maxRedirects)")
            }
            val nextUrl = currentRequest.url.resolve(location)
            if (nextUrl == null || !nextUrl.scheme.equals("https", ignoreCase = true)) {
                response.close()
                throw IOException("Blocked non-HTTPS redirect target")
            }
            response.close()
            redirects++
            currentRequest = currentRequest.newBuilder()
                .url(nextUrl)
                .build()
        }
    }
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
        if (!normalizedUrl.startsWith("https://", ignoreCase = true)) return null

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
        if (!url.startsWith("https://", ignoreCase = true)) return@withContext null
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
            followRedirects = false
            engine {
                config {
                    connectTimeout(5, TimeUnit.SECONDS)
                    readTimeout(6, TimeUnit.SECONDS)
                    callTimeout(6, TimeUnit.SECONDS)
                    dns(SafePublicDns())
                    followRedirects(false)
                    followSslRedirects(false)
                    addInterceptor(HttpsSafeRedirectInterceptor(maxRedirects = MAX_PREVIEW_REDIRECTS))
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
