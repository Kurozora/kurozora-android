package app.kurozora.core.feed.editing

/**
 * Turns what the keyboard did into what the composer keeps: Enter continues a list, and pasted
 * text loses carriage returns and no-break spaces, which the web's editor drops too.
 */
object ComposerInput {

    private val lineBreaks = Regex("\r\n?")

    fun apply(before: ComposerText, after: ComposerText): ComposerText {
        if (before.text == after.text) return after
        if (isEnter(before, after)) return MarkdownEditOps.smartNewline(before)
        return normalize(after)
    }

    /** Enter replaced the selection with a single line break and left the caret after it. */
    private fun isEnter(before: ComposerText, after: ComposerText): Boolean {
        val caret = before.start + 1
        if (after.start != caret || after.end != caret) return false
        val expectedLength = before.text.length - (before.end - before.start) + 1
        return after.text.length == expectedLength &&
            after.text[before.start] == '\n' &&
            after.text.regionMatches(0, before.text, 0, before.start) &&
            after.text.regionMatches(caret, before.text, before.end, before.text.length - before.end)
    }

    private fun normalize(value: ComposerText): ComposerText {
        val text = value.text
        if ('\r' !in text && '\u00A0' !in text) return value
        fun mapped(offset: Int): Int {
            val head = text.substring(0, offset)
            return head.replace(lineBreaks, "\n").length
        }
        return ComposerText(
            text = text.replace(lineBreaks, "\n").replace('\u00A0', ' '),
            selectionStart = mapped(value.selectionStart.coerceIn(0, text.length)),
            selectionEnd = mapped(value.selectionEnd.coerceIn(0, text.length)),
        )
    }
}
