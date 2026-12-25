package app.kurozora.ui.components.messages

import app.kurozora.core.feed.markdown.FeedMarkdownUrls
import java.net.URI

private val FEED_URL_REGEX = Regex(
    """https?://[A-Za-z0-9\-._~:/?#\[\]@!$&'()*+,;=%]+""",
    RegexOption.IGNORE_CASE,
)

private val HOST_FALLBACK_REGEX = Regex(
    """^https?://([^/?#:]+)""",
    RegexOption.IGNORE_CASE,
)

private val SCHEME_AND_AUTHORITY_REGEX = Regex(
    """^https?://[^/?#]+""",
    RegexOption.IGNORE_CASE,
)

private val EXCESS_BLANK_LINES_REGEX = Regex("""\n{3,}""")

private val DIRECT_IMAGE_EXTENSIONS = setOf(
    ".jpg",
    ".jpeg",
    ".png",
    ".gif",
    ".webp",
    ".avif",
    ".bmp",
)

private val UNCONDITIONAL_TRAILING_PUNCTUATION = setOf(
    '.', ',', ';', ':', '!', '?', '\'', '"', '`',
)

/**
 * Character range of a clickable URL inside [ParsedFeedMessageContent.displayText].
 */
data class FeedLinkSpan(
    val url: String,
    val start: Int,
    val end: Int,
)

/**
 * Tokenized representation of a feed post body separating:
 * - [displayText]: cleaned body text ready for rendering
 * - [links]: exact clickable URL spans within [displayText]
 * - [attachmentUrls]: deduplicated URLs (up to `maxAttachments`) eligible for media/embed previews
 */
data class ParsedFeedMessageContent(
    val displayText: String,
    val links: List<FeedLinkSpan>,
    val attachmentUrls: List<String>,
)

/**
 * Pure JVM host extractor without `android.net.Uri` so unit tests run cleanly on the JVM.
 */
fun hostOfUrl(url: String): String? {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return null
    val uriHost = runCatching { URI(trimmed).host }
        .getOrNull()
        ?.lowercase()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    if (uriHost != null) return uriHost
    return HOST_FALLBACK_REGEX.find(trimmed)
        ?.groupValues
        ?.getOrNull(1)
        ?.lowercase()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

private fun urlPathLowercase(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    val withoutAuthority = SCHEME_AND_AUTHORITY_REGEX.replaceFirst(trimmed, "")
    return withoutAuthority
        .substringBefore('?')
        .substringBefore('#')
        .lowercase()
}

private fun isGifProviderHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    return host == "tenor.com" ||
        host.endsWith(".tenor.com") ||
        host == "giphy.com" ||
        host.endsWith(".giphy.com")
}

/**
 * Returns true if [url]'s path (before `?` or `#`) ends with a common raster/animated image extension.
 */
fun isDirectImageUrl(url: String): Boolean {
    val path = urlPathLowercase(url)
    if (path.isEmpty() || !path.startsWith("/")) return false
    return DIRECT_IMAGE_EXTENSIONS.any { path.endsWith(it) }
}

/**
 * Returns true for `.gif` URLs or `.webp` URLs hosted on Tenor/Giphy CDN domains.
 */
fun isAnimatedMediaUrl(url: String): Boolean {
    val path = urlPathLowercase(url)
    if (path.endsWith(".gif")) return true
    if (path.endsWith(".webp") && isGifProviderHost(hostOfUrl(url))) return true
    return false
}

/**
 * Returns true for non-direct-image share pages on Tenor or Giphy (e.g. `https://tenor.com/view/...`).
 */
fun isGifSharePageUrl(url: String): Boolean {
    if (isDirectImageUrl(url)) return false
    return isGifProviderHost(hostOfUrl(url))
}

private val SCHEME_REGEX = Regex("^https?://", RegexOption.IGNORE_CASE)

/** "Https://…", as a phone keyboard may write it, with the scheme in lower case. */
internal fun lowerScheme(url: String): String = SCHEME_REGEX.replace(url) { it.value.lowercase() }

internal fun stripTrailingUrlPunctuation(rawUrl: String): String {
    var end = rawUrl.length
    while (end > 0) {
        val last = rawUrl[end - 1]
        val shouldStrip = when {
            last in UNCONDITIONAL_TRAILING_PUNCTUATION -> true
            last == ')' -> rawUrl.substring(0, end).count { it == ')' } >
                rawUrl.substring(0, end).count { it == '(' }
            last == ']' -> rawUrl.substring(0, end).count { it == ']' } >
                rawUrl.substring(0, end).count { it == '[' }
            last == '}' -> rawUrl.substring(0, end).count { it == '}' } >
                rawUrl.substring(0, end).count { it == '{' }
            else -> false
        }
        if (shouldStrip) {
            end--
        } else {
            break
        }
    }
    return rawUrl.substring(0, end)
}

/**
 * Tokenizes a feed post into clickable [ParsedFeedMessageContent.links] and deduplicated
 * [ParsedFeedMessageContent.attachmentUrls] (capped at [maxAttachments]).
 *
 * Standalone direct image/GIF URL lines that will render as media attachments are cleanly removed
 * from [ParsedFeedMessageContent.displayText] and excess blank lines are trimmed, while inline
 * and non-image links remain clickable in the message body.
 */
fun parseFeedMessageContent(
    content: String,
    maxAttachments: Int = 4,
): ParsedFeedMessageContent {
    if (content.isBlank()) {
        return ParsedFeedMessageContent(
            displayText = content.trim(),
            links = emptyList(),
            attachmentUrls = emptyList(),
        )
    }

    val limit = maxAttachments.coerceAtLeast(0)
    // Addresses inside spoilers or code get no card: a card would show what they hide.
    val shown = FeedMarkdownUrls.of(content).visible
    val deduplicatedUrls = LinkedHashSet<String>()
    for (match in FEED_URL_REGEX.findAll(content)) {
        val cleaned = stripTrailingUrlPunctuation(match.value)
        if (cleaned.length > "https://".length && hostOfUrl(cleaned) != null && FeedMarkdownUrls.isVisible(cleaned, shown)) {
            // "Https://" from a phone keyboard: the preview fetch wants the scheme in lower case.
            deduplicatedUrls.add(lowerScheme(cleaned))
        }
    }
    val attachmentUrls = deduplicatedUrls.take(limit)
    val attachmentUrlSet = attachmentUrls.toSet()

    // Remove lines that contain ONLY a standalone direct image/GIF URL that is included in attachments.
    val normalizedNewlines = content.replace("\r\n", "\n").replace('\r', '\n')
    val filteredLines = normalizedNewlines
        .split('\n')
        .filter { line ->
            val trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) return@filter true
            val match = FEED_URL_REGEX.find(trimmedLine) ?: return@filter true
            val cleaned = stripTrailingUrlPunctuation(match.value)
            val isStandaloneDirectImage = match.range.first == 0 &&
                trimmedLine.length == match.value.length &&
                isDirectImageUrl(cleaned) &&
                lowerScheme(cleaned) in attachmentUrlSet
            !isStandaloneDirectImage
        }

    val displayText = filteredLines
        .joinToString("\n")
        .replace(EXCESS_BLANK_LINES_REGEX, "\n\n")
        .trim()

    val links = buildList {
        for (match in FEED_URL_REGEX.findAll(displayText)) {
            val cleaned = stripTrailingUrlPunctuation(match.value)
            if (cleaned.isNotEmpty() && hostOfUrl(cleaned) != null) {
                val start = match.range.first
                val end = start + cleaned.length
                add(FeedLinkSpan(url = cleaned, start = start, end = end))
            }
        }
    }

    // Pictures the body already draws as a gallery get no second card.
    val drawn = FeedMarkdownUrls.of(displayText).drawn.map(::lowerScheme)

    return ParsedFeedMessageContent(
        displayText = displayText,
        links = links,
        attachmentUrls = attachmentUrls.filterNot { FeedMarkdownUrls.isVisible(it, drawn) },
    )
}
