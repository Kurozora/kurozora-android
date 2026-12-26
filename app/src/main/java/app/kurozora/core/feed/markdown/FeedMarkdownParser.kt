package app.kurozora.core.feed.markdown

import kotlin.math.max

/**
 * Feed markdown parser that mirrors the one kurozora.app serves (`markdown.js`), rule for rule.
 *
 * - [parseInline] is what the web editor runs on every keystroke: one pass over the whole text,
 *   no blocks. Its token offsets point into the input, so the editor can style text in place.
 * - [parseBlocks] is what the web runs to show a posted message: code blocks, tables and lists
 *   first, inline tokens for everything else, then 2–4 image addresses in a row become a gallery.
 *   Headings, small print, quotes and rules are the app's own, in the manner of Discord.
 *
 * The web's quirks are kept on purpose (for example, `_` inside a URL still starts italics), so a
 * message reads and counts the same everywhere. Change a rule here only together with the web.
 */
object FeedMarkdownParser {

    /** Checked in this order, as on the web: `**` before `*`, and `_` before `__`. */
    private val delimiters = listOf(
        "**" to FeedInlineStyle.Bold,
        "*" to FeedInlineStyle.Italic,
        "_" to FeedInlineStyle.Italic,
        "__" to FeedInlineStyle.Underline,
        "~~" to FeedInlineStyle.Strikethrough,
        "==" to FeedInlineStyle.Highlight,
        "||" to FeedInlineStyle.Spoiler,
        "^" to FeedInlineStyle.Superscript,
        "~" to FeedInlineStyle.Subscript,
    )

    /** Openers and closers of catalog tags. */
    val catalogBrackets: List<Pair<String, String>> = listOf("[[" to "]]", "『" to "』", "《" to "》")

    /** Characters where a run of plain text stops, so the next token can be tried. */
    private val textStops = charArrayOf('\\', '`', '*', '_', '~', '^', '|', '=', '[', '『', '《', ':', '@', '#')

    /** JavaScript's `\s`, which is wider than Java's ASCII-only default. */
    private const val JS_WHITESPACE = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"

    private val emojiName = Regex("[\\w+\\-]+")
    private val catalogQuery = Regex("^[A-Za-z0-9\\-_ ]{1,100}")
    // Phone keyboards capitalize the first word of a line, so "Https://" is a link too.
    private val urlPattern = Regex("^https?://[^$JS_WHITESPACE`<>\\[\\]()]+", RegexOption.IGNORE_CASE)
    private val mentionPattern = Regex("^@([\\w_]+)")
    private val hashtagPattern = Regex("^#([\\w-]+)")

    private val lineBreaks = Regex("\r\n?")
    private val codeFenceOpen = Regex("```[\\w+#-]*\\s*")
    private val codeFenceClose = Regex("```\\s*")
    private val tableSeparator = Regex("\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*")
    private val unescapedTrailingPipe = Regex("(?<!\\\\)\\|$")
    private val unescapedPipe = Regex("(?<!\\\\)\\|")
    private val listItem = Regex(" {0,3}(?:[-*]|(\\d{1,9})\\.) +(\\S.*)")
    private val checkbox = Regex("\\[([ xX])] +(.*)")
    private val heading = Regex(" {0,3}(#{1,3}) +(\\S.*)")
    private val subtext = Regex(" {0,3}-# +(\\S.*)")
    private val quoteLine = Regex(" {0,3}> ?(.*)")
    private val rule = Regex(" {0,3}(?:-{3,}|\\*{3,}|_{3,})\\s*")
    private val imageUrl = Regex("\\.(gif|png|jpe?g|webp|avif|bmp)(\\?.*)?$", RegexOption.IGNORE_CASE)

    /** Inline tokens for [text], with offsets into [text]. */
    fun parseInline(text: String): List<FeedInline> = inline(text, base = 0, inCode = false)

    /**
     * Blocks and inline tokens for a posted message, in reading order.
     *
     * Inline tokens between blocks keep offsets into their own run of lines, and those inside
     * table cells and list items into that cell or item: use [parseInline] for editor offsets.
     */
    fun parseBlocks(text: String): List<FeedToken> {
        val lines = text.replace(lineBreaks, "\n").split("\n")
        val tokens = mutableListOf<FeedToken>()
        val pending = mutableListOf<String>()
        fun flush() {
            tokens += inline(pending.joinToString("\n"), base = 0, inCode = false)
            pending.clear()
        }

        var index = 0
        while (index < lines.size) {
            val block = codeBlock(lines, index) ?: table(lines, index) ?: list(lines, index) ?: line(lines, index) ?: quote(lines, index)
            if (block == null) {
                pending += lines[index++]
                continue
            }
            while (pending.isNotEmpty() && pending.last().isBlank()) pending.removeAt(pending.lastIndex)
            flush()
            tokens += block.first
            index = block.second
            while (index < lines.size && lines[index].isBlank()) index++
        }
        flush()
        return groupGalleries(tokens)
    }

    /** True for an address the web shows as an image: it ends in .gif, .png, .jpg, .jpeg or .webp. */
    fun isImageUrl(url: String): Boolean = imageUrl.containsMatchIn(url)

    private fun inline(text: String, base: Int, inCode: Boolean): List<FeedInline> {
        val tokens = mutableListOf<FeedInline>()
        var position = 0
        scan@ while (position < text.length) {
            val char = text[position]

            if (!inCode && char == '\\' && position + 1 < text.length) {
                tokens += FeedInline.Text(text[position + 1].toString(), base + position, base + position + 2, isEscaped = true)
                position += 2
                continue
            }

            if (!inCode && char == '`') {
                val close = text.indexOf('`', position + 1)
                if (close != -1 && !text.substring(position + 1, close).contains('\n')) {
                    val children = inline(text.substring(position + 1, close), base + position + 1, inCode = true)
                    tokens += FeedInline.Code(children, base + position, base + close + 1)
                    position = close + 1
                    continue
                }
            }

            if (!inCode) {
                for ((marker, style) in delimiters) {
                    if (!text.startsWith(marker, position)) continue
                    val contentStart = position + marker.length
                    val close = text.indexOf(marker, contentStart)
                    if (close == -1 || close <= contentStart || text.substring(contentStart, close).contains('\n')) continue
                    val children = inline(text.substring(contentStart, close), base + contentStart, inCode = false)
                    val end = close + marker.length
                    tokens += FeedInline.Styled(style, marker, children, base + position, base + end)
                    position = end
                    continue@scan
                }
            }

            if (!inCode && char == ':') {
                val close = text.indexOf(':', position + 1)
                if (close != -1) {
                    val name = text.substring(position + 1, close)
                    if (emojiName.matches(name)) {
                        tokens += FeedInline.Emoji(name, base + position, base + close + 1)
                        position = close + 1
                        continue
                    }
                }
            }

            if (!inCode) {
                for ((opener, closer) in catalogBrackets) {
                    if (!text.startsWith(opener, position)) continue
                    val query = catalogQuery.find(text.substring(position + opener.length))?.value ?: continue
                    val queryEnd = position + opener.length + query.length
                    val isClosed = text.startsWith(closer, queryEnd)
                    val end = queryEnd + if (isClosed) closer.length else 0
                    tokens += FeedInline.CandidateMention(opener, query, if (isClosed) closer else "", base + position, base + end)
                    position = end
                    continue@scan
                }
            }

            if (!inCode && char == '[') {
                val labelEnd = text.indexOf(']', position)
                val hrefStart = if (labelEnd == -1) -1 else text.indexOf('(', labelEnd)
                val hrefEnd = if (hrefStart == -1) -1 else text.indexOf(')', hrefStart)
                if (labelEnd != -1 && hrefStart == labelEnd + 1 && hrefEnd != -1 &&
                    !text.substring(position + 1, labelEnd).contains('\n') &&
                    !text.substring(hrefStart + 1, hrefEnd).contains('\n')
                ) {
                    val rawHref = text.substring(hrefStart + 1, hrefEnd)
                    tokens += FeedInline.Link(
                        label = inline(text.substring(position + 1, labelEnd), base + position + 1, inCode = false),
                        href = inline(rawHref, base + hrefStart + 1, inCode = false),
                        rawHref = rawHref,
                        start = base + position,
                        end = base + hrefEnd + 1,
                    )
                    position = hrefEnd + 1
                    continue
                }
            }

            if (!inCode && text.startsWithHttp(position)) {
                val url = urlPattern.find(text.substring(position))?.value
                if (url != null) {
                    val scheme = url.substring(0, url.indexOf("://") + 3)
                    // Keep URL path characters literal so underscores never trigger italics or skew char counts.
                    val rest = url.substring(scheme.length)
                    val children = listOf(FeedInline.Text(rest, base + position + scheme.length, base + position + url.length))
                    tokens += FeedInline.Url(url, scheme, children, base + position, base + position + url.length)
                    position += url.length
                    continue
                }
            }

            if (!inCode && char == '@') {
                val match = mentionPattern.find(text.substring(position))
                if (match != null) {
                    val username = match.groupValues[1]
                    val children = inline(username, base + position + 1, inCode = false)
                    tokens += FeedInline.Mention(username, children, base + position, base + position + match.value.length)
                    position += match.value.length
                    continue
                }
            }

            if (!inCode && char == '#') {
                val match = hashtagPattern.find(text.substring(position))
                if (match != null) {
                    val tag = match.groupValues[1]
                    val children = inline(tag, base + position + 1, inCode = false)
                    tokens += FeedInline.Hashtag(tag, children, base + position, base + position + match.value.length)
                    position += match.value.length
                    continue
                }
            }

            var end = position + 1
            while (end < text.length && text[end] !in textStops && !text.startsWithHttp(end)) end++
            tokens += FeedInline.Text(text.substring(position, end), base + position, base + end)
            position = end
        }
        return tokens
    }

    private fun String.startsWithHttp(index: Int): Boolean =
        startsWith("http://", index, ignoreCase = true) || startsWith("https://", index, ignoreCase = true)

    private fun codeBlock(lines: List<String>, index: Int): Pair<FeedBlock, Int>? {
        if (!codeFenceOpen.matches(lines[index])) return null
        var close = index + 1
        while (close < lines.size && !codeFenceClose.matches(lines[close])) close++
        if (close >= lines.size) return null
        return FeedBlock.CodeBlock(lines.subList(index + 1, close).joinToString("\n")) to close + 1
    }

    private fun table(lines: List<String>, index: Int): Pair<FeedBlock, Int>? {
        val separator = lines.getOrNull(index + 1) ?: ""
        if (!lines[index].contains('|') || !separator.contains('|') || !tableSeparator.matches(separator)) return null

        fun cells(line: String): List<String> = line.trim()
            .removePrefix("|")
            .replace(unescapedTrailingPipe, "")
            .split(unescapedPipe)
            .map { it.trim() }

        val header = cells(lines[index])
        val alignments = cells(separator).map {
            when {
                it.endsWith(':') && it.startsWith(':') -> FeedTableAlignment.Center
                it.endsWith(':') -> FeedTableAlignment.Right
                else -> FeedTableAlignment.Left
            }
        }
        if (header.size != alignments.size) return null

        val rows = mutableListOf<List<List<FeedInline>>>()
        var next = index + 2
        while (next < lines.size && lines[next].contains('|')) {
            val row = cells(lines[next++])
            rows += header.indices.map { parseInline(row.getOrElse(it) { "" }) }
        }
        return FeedBlock.Table(header.map(::parseInline), alignments, rows) to next
    }

    private fun list(lines: List<String>, index: Int): Pair<FeedBlock, Int>? {
        val first = listItem.matchEntire(lines[index]) ?: return null
        val isOrdered = first.groups[1] != null
        val items = mutableListOf<FeedBlock.ListItem>()
        var next = index
        var match: MatchResult? = first
        while (match != null && (match.groups[1] != null) == isOrdered) {
            val body = match.groupValues[2]
            val task = checkbox.matchEntire(body)
            items += FeedBlock.ListItem(
                checked = task?.let { it.groupValues[1] != " " },
                content = parseInline(task?.groupValues?.get(2) ?: body),
            )
            next++
            match = lines.getOrNull(next)?.let(listItem::matchEntire)
        }
        val startNumber = first.groups[1]?.value?.toInt() ?: 1
        return FeedBlock.ListBlock(isOrdered, startNumber, items) to next
    }

    /** One-line blocks: a heading, small print or a rule. */
    private fun line(lines: List<String>, index: Int): Pair<FeedBlock, Int>? {
        val text = lines[index]
        heading.matchEntire(text)?.let { return FeedBlock.Heading(it.groupValues[1].length, parseInline(it.groupValues[2])) to index + 1 }
        subtext.matchEntire(text)?.let { return FeedBlock.Subtext(parseInline(it.groupValues[1])) to index + 1 }
        if (rule.matches(text)) return FeedBlock.Rule to index + 1
        return null
    }

    private fun quote(lines: List<String>, index: Int): Pair<FeedBlock, Int>? {
        if (quoteLine.matchEntire(lines[index]) == null) return null
        val quoted = mutableListOf<List<FeedInline>>()
        var next = index
        while (next < lines.size) {
            val match = quoteLine.matchEntire(lines[next]) ?: break
            quoted += parseInline(match.groupValues[1])
            next++
        }
        return FeedBlock.Quote(quoted) to next
    }

    /**
     * Folds 2–4 image addresses separated only by whitespace into one [FeedBlock.Gallery].
     * A single image, or five or more, stay as they are.
     */
    private fun groupGalleries(tokens: List<FeedToken>): List<FeedToken> {
        fun imageUrlOf(token: FeedToken?): String? =
            (token as? FeedInline.Url)?.url?.takeIf(::isImageUrl)

        fun isBlankText(token: FeedToken?): Boolean =
            token is FeedInline.Text && token.content.isBlank()

        val grouped = mutableListOf<FeedToken>()
        var index = 0
        while (index < tokens.size) {
            val urls = mutableListOf<String>()
            var afterLastUrl = index
            var cursor = index
            while (true) {
                val url = imageUrlOf(tokens.getOrNull(cursor)) ?: break
                urls += url
                afterLastUrl = ++cursor
                while (isBlankText(tokens.getOrNull(cursor))) cursor++
            }
            if (urls.size in 2..4) {
                grouped += FeedBlock.Gallery(urls)
                index = afterLastUrl
            } else {
                val end = max(afterLastUrl, index + 1)
                grouped += tokens.subList(index, end)
                index = end
            }
        }
        return grouped
    }
}
