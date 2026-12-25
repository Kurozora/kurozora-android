package app.kurozora.core.feed.editing

/** The buttons of the composer's formatting row, which mirror the kurozora.app toolbar. */
enum class ComposerFormat {
    Bold,
    Italic,
    Underline,
    Strikethrough,
    Code,
    Spoiler,
    Highlight,
    Superscript,
    Subscript,
    Heading,
    Quote,
    BulletList,
    NumberedList,
    Checklist,
    Table;

    /**
     * Applies this format to [value]. [columnHeading] names a new table's columns (1-based),
     * in the app's language, as the web does in its own.
     */
    fun apply(value: ComposerText, columnHeading: (Int) -> String): ComposerText = when (this) {
        Bold -> MarkdownEditOps.wrap(value, MarkdownEditOps.BOLD)
        Italic -> MarkdownEditOps.wrap(value, MarkdownEditOps.ITALIC)
        Underline -> MarkdownEditOps.wrap(value, MarkdownEditOps.UNDERLINE)
        Strikethrough -> MarkdownEditOps.wrap(value, MarkdownEditOps.STRIKETHROUGH)
        Code -> MarkdownEditOps.wrap(value, MarkdownEditOps.CODE)
        Spoiler -> MarkdownEditOps.wrap(value, MarkdownEditOps.SPOILER)
        Highlight -> MarkdownEditOps.wrap(value, MarkdownEditOps.HIGHLIGHT)
        Superscript -> MarkdownEditOps.wrap(value, MarkdownEditOps.SUPERSCRIPT)
        Subscript -> MarkdownEditOps.wrap(value, MarkdownEditOps.SUBSCRIPT)
        Heading -> MarkdownEditOps.cycleHeading(value)
        Quote -> MarkdownEditOps.toggleQuote(value)
        BulletList -> MarkdownEditOps.toggleList(value, MarkdownEditOps.BULLET_LIST)
        NumberedList -> MarkdownEditOps.toggleNumberedList(value)
        Checklist -> MarkdownEditOps.toggleList(value, MarkdownEditOps.CHECKLIST)
        Table -> MarkdownEditOps.insertTable(value, columnHeading(1), columnHeading(2))
    }
}

/** Checks a link typed into the composer's link dialog. */
object ComposerLink {

    private val scheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

    /**
     * The address to insert, with `https://` added when no scheme was typed, or null when it
     * is not a web address: the feed only turns `http` and `https` links into links.
     */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() } || trimmed.any { it in "()<>[]`" }) return null
        val url = if (scheme.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
        val lower = url.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        return url.takeIf { host.isNotEmpty() && '.' in host.trim('.') }
    }
}
