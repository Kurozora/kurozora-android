package app.kurozora.core.feed.markdown

/** How a stretch of the composer's text is drawn while it is being written. */
enum class EditorStyle {
    /** Markdown punctuation, such as `**` or a list's `- `: shown faded, never hidden. */
    Marker,
    Bold,
    Italic,
    Underline,
    Strikethrough,
    Highlight,
    Spoiler,
    Superscript,
    Subscript,
    Code,
    CodeBlock,
    Link,
    Mention,
    Hashtag,
    Emoji,
    CatalogTag,
    Heading1,
    Heading2,
    Heading3,
    /** `-# small print`. */
    Subtext,
    /** A `> ` line. */
    Quote,
}

/** [style] applies to `[start, end)` of the text. Spans may nest, as `**_a_**` does. */
data class EditorSpan(val style: EditorStyle, val start: Int, val end: Int)

/**
 * Styles markdown in place as it is typed, the way the kurozora.app editor does: the text never
 * changes, so the caret and selection stay where they are, and the markers stay visible but faded.
 */
object FeedMarkdownStyler {

    private val fence = Regex("^ {0,3}```.*$")
    private val listMarker = Regex("^ {0,3}(?:[-*]|\\d{1,9}\\.) +(?:\\[[ xX]] +)?")
    private val heading = Regex("^ {0,3}(#{1,3}) +(?=\\S)")
    private val subtext = Regex("^ {0,3}-# +(?=\\S)")
    private val quote = Regex("^ {0,3}> ?")
    private val rule = Regex("^ {0,3}(?:-{3,}|\\*{3,}|_{3,})\\s*$")
    private val tableSeparator = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")

    private val styleOf = mapOf(
        FeedInlineStyle.Bold to EditorStyle.Bold,
        FeedInlineStyle.Italic to EditorStyle.Italic,
        FeedInlineStyle.Underline to EditorStyle.Underline,
        FeedInlineStyle.Strikethrough to EditorStyle.Strikethrough,
        FeedInlineStyle.Highlight to EditorStyle.Highlight,
        FeedInlineStyle.Spoiler to EditorStyle.Spoiler,
        FeedInlineStyle.Superscript to EditorStyle.Superscript,
        FeedInlineStyle.Subscript to EditorStyle.Subscript,
    )

    fun spans(text: String): List<EditorSpan> {
        val spans = mutableListOf<EditorSpan>()
        val codeBlocks = lineSpans(text, spans)
        val inline = mutableListOf<EditorSpan>()
        FeedMarkdownParser.parseInline(text).forEach { inline.addInline(it, text) }
        // Nothing is formatted inside a code block.
        spans += inline.filter { span -> codeBlocks.none { span.start <= it.last && span.end > it.first } }
        return spans
    }

    /** Adds code blocks, headings, small print, quotes, rules, list markers and table rules, and returns the code blocks' ranges. */
    private fun lineSpans(text: String, spans: MutableList<EditorSpan>): List<IntRange> {
        val codeBlocks = mutableListOf<IntRange>()
        var lineStart = 0
        var openFence = -1
        var openFenceLine = -1
        while (lineStart <= text.length) {
            val lineEnd = text.indexOf('\n', lineStart).let { if (it == -1) text.length else it }
            val line = text.substring(lineStart, lineEnd)
            when {
                fence.matches(line) -> {
                    spans += EditorSpan(EditorStyle.Marker, lineStart, lineEnd)
                    if (openFence == -1) {
                        openFence = lineEnd + 1
                        openFenceLine = lineStart
                    } else {
                        if (lineStart > openFence) {
                            spans += EditorSpan(EditorStyle.CodeBlock, openFence, lineStart - 1)
                        }
                        codeBlocks += openFenceLine until lineEnd
                        openFence = -1
                    }
                }
                openFence != -1 -> Unit
                tableSeparator.matches(line) && '-' in line -> spans += EditorSpan(EditorStyle.Marker, lineStart, lineEnd)
                line.trimStart().startsWith('|') -> line.forEachIndexed { index, char ->
                    if (char == '|' && (index == 0 || line[index - 1] != '\\')) {
                        spans += EditorSpan(EditorStyle.Marker, lineStart + index, lineStart + index + 1)
                    }
                }
                rule.matches(line) -> spans += EditorSpan(EditorStyle.Marker, lineStart, lineEnd)
                heading.find(line) != null -> {
                    val marker = heading.find(line)!!
                    val style = when (marker.groupValues[1].length) {
                        1 -> EditorStyle.Heading1
                        2 -> EditorStyle.Heading2
                        else -> EditorStyle.Heading3
                    }
                    spans += EditorSpan(style, lineStart, lineEnd)
                    spans += EditorSpan(EditorStyle.Marker, lineStart, lineStart + marker.value.length)
                }
                subtext.find(line) != null -> {
                    spans += EditorSpan(EditorStyle.Subtext, lineStart, lineEnd)
                    spans += EditorSpan(EditorStyle.Marker, lineStart, lineStart + subtext.find(line)!!.value.length)
                }
                quote.find(line) != null -> {
                    spans += EditorSpan(EditorStyle.Quote, lineStart, lineEnd)
                    spans += EditorSpan(EditorStyle.Marker, lineStart, lineStart + quote.find(line)!!.value.length)
                }
                else -> listMarker.find(line)?.let { spans += EditorSpan(EditorStyle.Marker, lineStart, lineStart + it.value.length) }
            }
            lineStart = lineEnd + 1
        }
        // Highlight in-progress fenced code blocks while the user is still typing before closing ```.
        if (openFence != -1) {
            if (text.length > openFence) {
                spans += EditorSpan(EditorStyle.CodeBlock, openFence, text.length)
            }
            codeBlocks += openFenceLine until text.length
        }
        return codeBlocks
    }

    private fun MutableList<EditorSpan>.addInline(token: FeedInline, text: String) {
        when (token) {
            is FeedInline.Text -> if (token.isEscaped) add(EditorSpan(EditorStyle.Marker, token.start, token.start + 1))
            is FeedInline.Styled -> {
                val markerLength = token.marker.length
                add(EditorSpan(EditorStyle.Marker, token.start, token.start + markerLength))
                add(EditorSpan(styleOf.getValue(token.style), token.start + markerLength, token.end - markerLength))
                add(EditorSpan(EditorStyle.Marker, token.end - markerLength, token.end))
                token.children.forEach { addInline(it, text) }
            }
            is FeedInline.Code -> {
                add(EditorSpan(EditorStyle.Code, token.start, token.end))
                add(EditorSpan(EditorStyle.Marker, token.start, token.start + 1))
                add(EditorSpan(EditorStyle.Marker, token.end - 1, token.end))
            }
            is FeedInline.Emoji -> add(EditorSpan(EditorStyle.Emoji, token.start, token.end))
            is FeedInline.CandidateMention -> {
                add(EditorSpan(EditorStyle.CatalogTag, token.start, token.end))
                add(EditorSpan(EditorStyle.Marker, token.start, token.start + token.opener.length))
                if (token.closer.isNotEmpty()) {
                    add(EditorSpan(EditorStyle.Marker, token.end - token.closer.length, token.end))
                }
            }
            is FeedInline.Link -> {
                val labelEnd = text.indexOf("](", token.start)
                add(EditorSpan(EditorStyle.Link, token.start + 1, labelEnd))
                add(EditorSpan(EditorStyle.Marker, token.start, token.start + 1))
                // `](address)` is shown faded: what matters while writing is the label.
                add(EditorSpan(EditorStyle.Marker, labelEnd, token.end))
                token.label.forEach { addInline(it, text) }
            }
            is FeedInline.Url -> add(EditorSpan(EditorStyle.Link, token.start, token.end))
            is FeedInline.Mention -> add(EditorSpan(EditorStyle.Mention, token.start, token.end))
            is FeedInline.Hashtag -> add(EditorSpan(EditorStyle.Hashtag, token.start, token.end))
        }
    }
}
