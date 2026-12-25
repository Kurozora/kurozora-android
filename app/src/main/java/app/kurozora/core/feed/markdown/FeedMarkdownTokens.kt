package app.kurozora.core.feed.markdown

/**
 * Tokens produced by [FeedMarkdownParser].
 *
 * The shapes follow the token objects of the feed markdown parser served by kurozora.app
 * (`markdown.js`), so a message renders and counts the same on Android as on the web.
 */
sealed interface FeedToken

/**
 * A token that lives inside a line of text.
 *
 * [start] and [end] (exclusive) are offsets into the string the token was parsed from. For
 * [FeedMarkdownParser.parseInline] that is the whole input, which is what the editor uses to
 * style text in place.
 */
sealed interface FeedInline : FeedToken {
    val start: Int
    val end: Int

    /** Plain text, or an escaped character when [isEscaped] (the backslash is not part of [content]). */
    data class Text(
        val content: String,
        override val start: Int,
        override val end: Int,
        val isEscaped: Boolean = false,
    ) : FeedInline

    /** Text wrapped in a pair of [marker]s, such as `**bold**` or `||spoiler||`. */
    data class Styled(
        val style: FeedInlineStyle,
        val marker: String,
        val children: List<FeedInline>,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** `` `code` ``. [children] are only [Text] tokens: nothing is formatted inside code. */
    data class Code(
        val children: List<FeedInline>,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** A `:token:` glyph: a sticker, a custom emoji or one of the web's named emoji. */
    data class Emoji(
        val name: String,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** A catalog tag such as `[[Naruto]]`, `『Naruto』` or `《Naruto》`. [closer] is empty while unclosed. */
    data class CandidateMention(
        val opener: String,
        val content: String,
        val closer: String,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** `[label](href)`. Both halves are parsed as markdown, as on the web. */
    data class Link(
        val label: List<FeedInline>,
        val href: List<FeedInline>,
        val rawHref: String,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** A bare `http(s)://` address. [children] hold the part after [scheme]. */
    data class Url(
        val url: String,
        val scheme: String,
        val children: List<FeedInline>,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** `@username`. */
    data class Mention(
        val username: String,
        val children: List<FeedInline>,
        override val start: Int,
        override val end: Int,
    ) : FeedInline

    /** `#hashtag`. */
    data class Hashtag(
        val tag: String,
        val children: List<FeedInline>,
        override val start: Int,
        override val end: Int,
    ) : FeedInline
}

enum class FeedInlineStyle {
    Bold,
    Italic,
    Underline,
    Strikethrough,
    Highlight,
    Spoiler,
    Superscript,
    Subscript,
}

enum class FeedTableAlignment { Left, Center, Right }

/** Block tokens, produced only by [FeedMarkdownParser.parseBlocks]. */
sealed interface FeedBlock : FeedToken {

    /** A fenced code block. [content] is shown verbatim. */
    data class CodeBlock(val content: String) : FeedBlock

    data class Table(
        val header: List<List<FeedInline>>,
        val alignments: List<FeedTableAlignment>,
        val rows: List<List<List<FeedInline>>>,
    ) : FeedBlock

    data class ListBlock(
        val isOrdered: Boolean,
        val startNumber: Int,
        val items: List<ListItem>,
    ) : FeedBlock

    /** [checked] is null for a plain item and true/false for a checklist item. */
    data class ListItem(val checked: Boolean?, val content: List<FeedInline>)

    /** `# Title`, `## Title` or `### Title`: [level] is 1 to 3. */
    data class Heading(val level: Int, val content: List<FeedInline>) : FeedBlock

    /** `-# small print`, drawn small and muted. */
    data class Subtext(val content: List<FeedInline>) : FeedBlock

    /** A run of `> ` lines, one entry per line. */
    data class Quote(val lines: List<List<FeedInline>>) : FeedBlock

    /** `---`, `***` or `___` alone on a line. */
    data object Rule : FeedBlock

    /** Two to four image addresses in a row, shown as one tiled gallery. */
    data class Gallery(val urls: List<String>) : FeedBlock
}
