package app.kurozora.core.feed.editing

import app.kurozora.core.feed.mentions.MentionTrigger
import kotlin.math.max
import kotlin.math.min

/** Composer text with its selection; [selectionStart] == [selectionEnd] is a caret. */
data class ComposerText(
    val text: String,
    val selectionStart: Int = text.length,
    val selectionEnd: Int = selectionStart,
) {
    /** The selection with start before end, both clamped to the text. */
    val start: Int get() = min(selectionStart, selectionEnd).coerceIn(0, text.length)
    val end: Int get() = max(selectionStart, selectionEnd).coerceIn(0, text.length)
    val selectedText: String get() = text.substring(start, end)
}

/**
 * The kurozora.app composer's editing commands as pure functions, so the Android editor behaves
 * the same: what each button inserts, where the caret lands, and how Enter continues a list.
 */
object MarkdownEditOps {

    const val BOLD = "**"
    const val ITALIC = "_"
    const val UNDERLINE = "__"
    const val STRIKETHROUGH = "~~"
    const val CODE = "`"
    const val HIGHLIGHT = "=="
    const val SPOILER = "||"
    const val SUPERSCRIPT = "^"
    const val SUBSCRIPT = "~"

    const val BULLET_LIST = "- "
    const val CHECKLIST = "- [ ] "

    private val listMarker = Regex("^(?:[-*] (?:\\[[ xX]] )?|\\d{1,9}\\. )")
    private val continuableMarker = Regex("^(?:([-*] )(\\[[ xX]] )?|(\\d{1,9})\\. )")
    private val nonEmptyLine = Regex("[^\\n]+")

    /** Replaces the selection with [insert] and puts the caret (or selection) where asked. */
    fun replaceRange(
        value: ComposerText,
        start: Int,
        end: Int,
        insert: String,
        selectionStart: Int = start + insert.length,
        selectionEnd: Int = selectionStart,
    ): ComposerText = ComposerText(
        text = value.text.substring(0, start) + insert + value.text.substring(end),
        selectionStart = selectionStart,
        selectionEnd = selectionEnd,
    )

    fun replaceSelection(value: ComposerText, insert: String): ComposerText =
        replaceRange(value, value.start, value.end, insert)

    /**
     * Wraps the selection in [marker], line by line since inline formatting can't span lines.
     * With nothing selected it inserts a pair and puts the caret between them. Code over several
     * lines becomes a fenced block.
     */
    fun wrap(value: ComposerText, marker: String): ComposerText {
        val selected = value.selectedText
        return when {
            selected.isEmpty() ->
                replaceRange(value, value.start, value.end, marker + marker, value.start + marker.length)
            marker == CODE && selected.contains('\n') ->
                insertBlock(value, "```\n$selected\n```")
            else ->
                replaceRange(value, value.start, value.end, selected.replace(nonEmptyLine) { marker + it.value + marker })
        }
    }

    /**
     * Inserts [block] on lines of its own, adding a line break before or after when needed.
     * [selectionOffset] and [selectionLength] place the selection inside [block].
     */
    fun insertBlock(
        value: ComposerText,
        block: String,
        selectionOffset: Int = block.length,
        selectionLength: Int = 0,
    ): ComposerText {
        val start = value.start
        val end = value.end
        val before = if (start == lineStartBefore(value.text, start)) "" else "\n"
        val after = if (value.text.getOrNull(end) == '\n') "" else "\n"
        val selectionStart = start + before.length + selectionOffset
        return replaceRange(value, start, end, before + block + after, selectionStart, selectionStart + selectionLength)
    }

    /**
     * Turns the selected lines into a list with [marker], replacing any other list marker; if
     * every line already has [marker] (a ticked box counts as unticked), removes it instead.
     */
    fun toggleList(value: ComposerText, marker: String): ComposerText {
        val text = value.text
        val lineStart = lineStartBefore(text, value.start)
        val nextBreak = text.indexOf('\n', value.end)
        val lineEnd = if (nextBreak == -1) text.length else nextBreak
        val lines = text.substring(lineStart, lineEnd).split("\n")

        fun markerOf(line: String): String = listMarker.find(line)?.value ?: ""

        val isApplied = lines.all { markerOf(it).replaceFirst(Regex("[xX]"), " ") == marker }
        val replaced = lines.joinToString("\n") { line ->
            (if (isApplied) "" else marker) + line.substring(markerOf(line).length)
        }
        return replaceRange(value, lineStart, lineEnd, replaced)
    }

    /** A two-column table template with the first heading selected. */
    fun insertTable(value: ComposerText, firstHeading: String, secondHeading: String): ComposerText =
        insertBlock(value, "| $firstHeading | $secondHeading |\n| --- | --- |\n|  |  |", 2, firstHeading.length)

    /** `[label](url)` in place of the selection; [label] defaults to the selection, then the address. */
    fun insertLink(value: ComposerText, url: String, label: String = value.selectedText): ComposerText {
        if (url.isEmpty()) return value
        return replaceSelection(value, "[${label.ifEmpty { url }}]($url)")
    }

    /** Inserts a sticker or custom emoji as its `:token:`. */
    fun insertGlyph(value: ComposerText, token: String): ComposerText = replaceSelection(value, ":$token:")

    /**
     * Enter: continues a bullet, checklist or numbered list on the next line, and leaves the list
     * when the current item is empty. Anywhere else it is a plain line break.
     */
    fun smartNewline(value: ComposerText): ComposerText {
        val start = value.start
        val end = value.end
        val lineStart = lineStartBefore(value.text, start)
        val line = value.text.substring(lineStart, start)
        val marker = continuableMarker.find(line)
        if (marker == null || start != end) return replaceRange(value, start, end, "\n")
        if (line == marker.value) return replaceRange(value, lineStart, start, "")

        val number = marker.groups[3]?.value
        val nextMarker = if (number != null) {
            "${number.toLong() + 1}. "
        } else {
            marker.groupValues[1] + if (marker.groups[2] != null) "[ ] " else ""
        }
        return replaceRange(value, start, end, "\n$nextMarker")
    }

    /**
     * Replaces the query typed after a mention trigger with the chosen [slug], closing a catalog
     * tag and adding a space, and puts the caret after it.
     */
    fun insertMention(value: ComposerText, trigger: MentionTrigger, slug: String): ComposerText {
        val token = trigger.opener + slug + trigger.closer + " "
        val caret = trigger.queryStart + token.length
        return replaceRange(value, trigger.queryStart, value.start, token, caret)
    }

    fun lineStartBefore(text: String, offset: Int): Int =
        if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1
}
