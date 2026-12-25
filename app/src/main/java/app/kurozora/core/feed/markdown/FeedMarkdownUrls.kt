package app.kurozora.core.feed.markdown

/**
 * Which web addresses of a message may get a preview card under it.
 *
 * Cards show what an address points to, so an address the message hides must not get one: one
 * inside a spoiler would show the picture or title the spoiler covers, and one inside code is
 * quoted, not shared. Addresses the body already draws as a gallery are left out too, so a
 * picture never shows twice.
 */
object FeedMarkdownUrls {

    data class Found(
        /** Addresses in the open text, links' targets included, in reading order. */
        val visible: List<String>,
        /** Addresses the body draws itself, as a gallery. */
        val drawn: List<String>,
    )

    fun of(text: String): Found {
        val visible = mutableListOf<String>()
        val drawn = mutableListOf<String>()
        FeedMarkdownParser.parseBlocks(text).forEach { token ->
            when (token) {
                is FeedInline -> collect(token, visible)
                is FeedBlock.CodeBlock -> Unit
                is FeedBlock.Gallery -> {
                    visible += token.urls
                    drawn += token.urls
                }
                is FeedBlock.ListBlock -> token.items.forEach { item -> item.content.forEach { collect(it, visible) } }
                is FeedBlock.Table -> (listOf(token.header) + token.rows).forEach { row -> row.forEach { cell -> cell.forEach { collect(it, visible) } } }
                is FeedBlock.Heading -> token.content.forEach { collect(it, visible) }
                is FeedBlock.Subtext -> token.content.forEach { collect(it, visible) }
                is FeedBlock.Quote -> token.lines.forEach { line -> line.forEach { collect(it, visible) } }
                FeedBlock.Rule -> Unit
            }
        }
        return Found(visible.distinct(), drawn.distinct())
    }

    /**
     * True when [url], as a looser scan of the raw text found it, is one of [visible]. The parser
     * stops an address at `(` and keeps a final `.`, so `…/Foo_(bar)` matches `…/Foo_`; a longer
     * address that only starts like a visible one does not, so a hidden one never slips through.
     */
    fun isVisible(url: String, visible: Collection<String>): Boolean = visible.any { seen ->
        val clean = seen.trimEnd('.', ',', ';', ':', '!', '?', '\'', '"')
        url == seen || url == clean || (url.startsWith(clean) && url.getOrNull(clean.length) == '(')
    }

    private fun collect(token: FeedInline, into: MutableList<String>) {
        when (token) {
            is FeedInline.Url -> into += token.url
            is FeedInline.Link -> {
                val href = token.rawHref.trim()
                if (href.startsWith("https://", ignoreCase = true) || href.startsWith("http://", ignoreCase = true)) into += href
                token.label.forEach { collect(it, into) }
            }
            is FeedInline.Styled -> if (token.style != FeedInlineStyle.Spoiler) token.children.forEach { collect(it, into) }
            else -> Unit
        }
    }
}
