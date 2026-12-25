package app.kurozora.core.feed.markdown

/**
 * Counts characters toward a feed message's limit the way the kurozora.app editor does.
 *
 * - Markdown markers (`**`, `||`, backticks, `[`, `](`, `)`, the `https://` of a bare address)
 *   are not counted, and neither are line breaks.
 * - Text counts in UTF-16 units, as JavaScript's `length` does: most emoji count 2, and a
 *   joined emoji sequence counts every part.
 * - A `:token:` glyph (sticker or custom emoji) counts 1.
 * - A link counts its label and its address.
 * - A catalog tag such as `[[Naruto]]` counts nothing.
 */
object FeedCharCounter {

    fun count(text: String): Int = count(FeedMarkdownParser.parseInline(text))

    fun count(tokens: List<FeedInline>): Int {
        var total = 0
        walk(tokens) { _, weight -> total += weight; false }
        return total
    }

    /**
     * Offset in [text] of the first character that no longer fits in [limit], or null when the
     * whole text fits. The editor marks everything from there on.
     */
    fun overflowStart(text: String, limit: Int): Int? {
        var total = 0
        var overflow: Int? = null
        walk(FeedMarkdownParser.parseInline(text)) { offset, weight ->
            if (weight > 0 && total >= limit) {
                overflow = offset
                true
            } else {
                total += weight
                false
            }
        }
        return overflow
    }

    /**
     * Visits every counted piece in reading order with its offset and weight; stops when [visit]
     * returns true. Returns true if it stopped early.
     */
    private fun walk(tokens: List<FeedInline>, visit: (offset: Int, weight: Int) -> Boolean): Boolean {
        for (token in tokens) {
            val stopped = when (token) {
                is FeedInline.Text -> {
                    val firstOffset = if (token.isEscaped) token.start + 1 else token.start
                    var index = 0
                    var stop = false
                    while (index < token.content.length && !stop) {
                        val char = token.content[index]
                        val width = if (Character.isHighSurrogate(char) && index + 1 < token.content.length) 2 else 1
                        val weight = if (char == '\n' || char == '\r') 0 else width
                        stop = visit(firstOffset + index, weight)
                        index += width
                    }
                    stop
                }
                is FeedInline.Emoji -> visit(token.start, 1)
                is FeedInline.Styled -> walk(token.children, visit)
                is FeedInline.Code -> walk(token.children, visit)
                is FeedInline.Mention -> walk(token.children, visit)
                is FeedInline.Hashtag -> walk(token.children, visit)
                is FeedInline.Url -> walk(token.children, visit)
                is FeedInline.Link -> walk(token.label, visit) || walk(token.href, visit)
                is FeedInline.CandidateMention -> false
            }
            if (stopped) return true
        }
        return false
    }
}
