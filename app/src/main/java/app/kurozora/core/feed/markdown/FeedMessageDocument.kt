package app.kurozora.core.feed.markdown

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.kurozora.ui.components.messages.FeedLinkSpan
import app.kurozora.ui.components.messages.hostOfUrl
import app.kurozora.ui.components.messages.isDirectImageUrl
import app.kurozora.ui.components.messages.lowerScheme
import app.kurozora.ui.components.messages.stripTrailingUrlPunctuation

/**
 * Single typography token shared between the composer's preview and the live feed cards,
 * guaranteeing a post looks identical before and after it is sent.
 */
object FeedBodyTypography {
    val fontSize: TextUnit = 15.sp
    val lineHeight: TextUnit = 21.sp
}

/**
 * Single-pass parsed representation of a feed post body.
 *
 * Replaces redundant `parseBlocks` passes across tokenization, plain-text extraction, spoiler
 * filtering and markdown rendering, and preserves 2–4 standalone image URL lines as a tiled
 * [galleryUrls] block instead of stripping them into tall stacked cards.
 */
data class FeedMessageDocument(
    val sanitizedText: String,
    val displayText: String,
    val blocks: List<Any>,
    val galleryUrls: List<String>,
    val singleMediaUrls: List<String>,
    val linkPreviewUrls: List<String>,
    val links: List<FeedLinkSpan>,
    val plainText: String,
) {
    /** All non-gallery attachment URLs in order (standalone media first, then capped link previews). */
    val cardAttachmentUrls: List<String> get() = singleMediaUrls + linkPreviewUrls

    companion object {
        const val MAX_LINK_CARDS_IN_FEED = 2
        private const val MAX_GALLERY_ITEMS = 4
        private val urlRegex = Regex("""https?://[A-Za-z0-9\-._~:/?#\[\]@!$&'()*+,;=%]+""", RegexOption.IGNORE_CASE)
        private val excessBlankLines = Regex("""\n{3,}""")

        fun parse(
            rawContent: String,
            maxLinkCards: Int = MAX_LINK_CARDS_IN_FEED,
            maxMediaItems: Int = MAX_GALLERY_ITEMS,
        ): FeedMessageDocument {
            val sanitized = rawContent
                .replace("\uFFFC", "")
                .replace("\r\n", "\n")
                .replace('\r', '\n')
            if (sanitized.isBlank()) {
                return FeedMessageDocument(
                    sanitizedText = "",
                    displayText = "",
                    blocks = emptyList(),
                    galleryUrls = emptyList(),
                    singleMediaUrls = emptyList(),
                    linkPreviewUrls = emptyList(),
                    links = emptyList(),
                    plainText = "",
                )
            }

            // First pass on sanitized input to discover which URLs are outside spoilers & code blocks.
            val rawTokens = FeedMarkdownParser.parseBlocks(sanitized)
            val visibleUrls = LinkedHashSet<String>()
            val drawnGalleryUrls = LinkedHashSet<String>()
            collectVisibleAndDrawn(rawTokens, visibleUrls, drawnGalleryUrls)

            // Collect standalone direct-image URL lines (only if visible, i.e., not inside spoiler/code).
            val standaloneImageUrls = LinkedHashSet<String>()
            val filteredLines = sanitized.split('\n').filter { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@filter true
                val match = urlRegex.find(trimmed) ?: return@filter true
                val cleaned = stripTrailingUrlPunctuation(match.value)
                val normalized = lowerScheme(cleaned)
                val isStandalone = match.range.first == 0 &&
                    trimmed.length == match.value.length &&
                    isDirectImageUrl(cleaned) &&
                    FeedMarkdownUrls.isVisible(normalized, visibleUrls)
                if (isStandalone) {
                    standaloneImageUrls.add(normalized)
                    false
                } else {
                    true
                }
            }

            val displayText = filteredLines
                .joinToString("\n")
                .replace(excessBlankLines, "\n\n")
                .trim()

            // Parse the cleaned body text once (reuse rawTokens if nothing was stripped).
            val finalTokens = if (displayText == sanitized.trim()) rawTokens else FeedMarkdownParser.parseBlocks(displayText)
            val blocks = groupFeedBlocks(finalTokens)
            val finalDrawnUrls = finalTokens.filterIsInstance<FeedBlock.Gallery>().flatMap { it.urls }.toSet()

            // Build unified media gallery when 2–4 standalone images exist (and weren't already drawn inline).
            val galleryFromLines = standaloneImageUrls
                .filterNot { FeedMarkdownUrls.isVisible(it, finalDrawnUrls) }
                .take(maxMediaItems.coerceAtLeast(0))
            val useLineGallery = galleryFromLines.size in 2..MAX_GALLERY_ITEMS
            val galleryUrls = if (useLineGallery) galleryFromLines else emptyList()
            val singleMediaUrls = if (useLineGallery) {
                emptyList()
            } else {
                galleryFromLines
            }

            val mediaSeen = (galleryUrls + singleMediaUrls + finalDrawnUrls.map(::lowerScheme)).toSet()
            val linkPreviewUrls = LinkedHashSet<String>()
            for (url in visibleUrls) {
                val normalized = lowerScheme(stripTrailingUrlPunctuation(url))
                if (normalized.length <= "https://".length || hostOfUrl(normalized) == null) continue
                if (isDirectImageUrl(normalized)) continue
                if (FeedMarkdownUrls.isVisible(normalized, mediaSeen)) continue
                linkPreviewUrls.add(normalized)
                if (linkPreviewUrls.size >= maxLinkCards.coerceAtLeast(0)) break
            }

            val links = buildList {
                for (match in urlRegex.findAll(displayText)) {
                    val cleaned = stripTrailingUrlPunctuation(match.value)
                    if (cleaned.isNotEmpty() && hostOfUrl(cleaned) != null) {
                        add(FeedLinkSpan(url = cleaned, start = match.range.first, end = match.range.first + cleaned.length))
                    }
                }
            }

            val plainText = FeedMarkdownPlainText.ofTokens(finalTokens)

            return FeedMessageDocument(
                sanitizedText = sanitized,
                displayText = displayText,
                blocks = blocks,
                galleryUrls = galleryUrls,
                singleMediaUrls = singleMediaUrls,
                linkPreviewUrls = linkPreviewUrls.toList(),
                links = links,
                plainText = plainText,
            )
        }

        internal fun groupFeedBlocks(tokens: List<FeedToken>): List<Any> {
            val grouped = mutableListOf<Any>()
            var paragraph = mutableListOf<FeedInline>()
            tokens.forEach { token ->
                if (token is FeedInline) {
                    paragraph.add(token)
                } else {
                    if (paragraph.isNotEmpty()) grouped.add(paragraph)
                    paragraph = mutableListOf()
                    grouped.add(token)
                }
            }
            if (paragraph.isNotEmpty()) grouped.add(paragraph)
            return grouped
        }

        private fun collectVisibleAndDrawn(
            tokens: List<FeedToken>,
            visible: MutableSet<String>,
            drawn: MutableSet<String>,
        ) {
            fun collectInline(token: FeedInline) {
                when (token) {
                    is FeedInline.Url -> visible += token.url
                    is FeedInline.Link -> {
                        val href = token.rawHref.trim()
                        if (href.startsWith("https://", ignoreCase = true) || href.startsWith("http://", ignoreCase = true)) {
                            visible += href
                        }
                        token.label.forEach(::collectInline)
                    }
                    is FeedInline.Styled -> if (token.style != FeedInlineStyle.Spoiler) token.children.forEach(::collectInline)
                    else -> Unit
                }
            }
            tokens.forEach { token ->
                when (token) {
                    is FeedInline -> collectInline(token)
                    is FeedBlock.CodeBlock, FeedBlock.Rule -> Unit
                    is FeedBlock.Gallery -> {
                        visible += token.urls
                        drawn += token.urls
                    }
                    is FeedBlock.ListBlock -> token.items.forEach { item -> item.content.forEach(::collectInline) }
                    is FeedBlock.Table -> (listOf(token.header) + token.rows).forEach { row -> row.forEach { cell -> cell.forEach(::collectInline) } }
                    is FeedBlock.Heading -> token.content.forEach(::collectInline)
                    is FeedBlock.Subtext -> token.content.forEach(::collectInline)
                    is FeedBlock.Quote -> token.lines.forEach { line -> line.forEach(::collectInline) }
                }
            }
        }
    }
}
