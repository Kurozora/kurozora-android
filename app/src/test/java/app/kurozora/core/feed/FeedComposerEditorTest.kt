package app.kurozora.core.feed

import app.kurozora.core.feed.editing.ComposerFormat
import app.kurozora.core.feed.editing.ComposerInput
import app.kurozora.core.feed.editing.ComposerLink
import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.editing.EditHistory
import app.kurozora.core.feed.markdown.EditorSpan
import app.kurozora.core.feed.markdown.EditorStyle
import app.kurozora.core.feed.markdown.FeedMarkdownStyler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedComposerEditorTest {

    private fun typed(text: String) = ComposerText(text)

    /** Types [chars] one at a time at the end, recording each keystroke. */
    private fun EditHistory.type(start: ComposerText, chars: String): ComposerText =
        chars.fold(start) { before, char ->
            typed(before.text + char).also { record(before, it) }
        }

    @Test
    fun typingAWordIsOneUndoStepAndASpaceStartsTheNext() {
        val history = EditHistory()
        val afterHello = history.type(typed(""), "hello")
        val afterWorld = history.type(afterHello, " world")

        assertEquals("hello", history.undo(afterWorld)?.text)
        assertEquals("", history.undo(afterHello)?.text)
        assertFalse(history.canUndo)
        assertEquals("hello", history.redo(typed(""))?.text)
    }

    @Test
    fun aFormattingCommandIsItsOwnStepAndANewEditClearsRedo() {
        val history = EditHistory()
        val word = history.type(typed(""), "hi")
        val selected = word.copy(selectionStart = 0, selectionEnd = 2)
        history.record(word, selected) // selection only: not a step
        val bold = ComposerFormat.Bold.apply(selected) { "Column $it" }
        history.record(selected, bold)
        assertEquals("**hi**", bold.text)

        val undone = history.undo(bold)
        assertEquals("hi", undone?.text)
        assertTrue(history.canRedo)
        history.record(undone!!, typed("hi!"))
        assertFalse(history.canRedo)
    }

    @Test
    fun enterContinuesAListAndLeavesItOnAnEmptyItem() {
        val before = typed("- [ ] milk")
        val enter = ComposerInput.apply(before, ComposerText("- [ ] milk\n", 11))
        assertEquals("- [ ] milk\n- [ ] ", enter.text)
        assertEquals(enter.text.length, enter.selectionStart)

        val leave = ComposerInput.apply(enter, ComposerText(enter.text + "\n", enter.text.length + 1))
        assertEquals("- [ ] milk\n", leave.text)

        val numbered = ComposerInput.apply(typed("9. nine"), ComposerText("9. nine\n", 8))
        assertEquals("9. nine\n10. ", numbered.text)
    }

    @Test
    fun enterInTheMiddleOfALineAndPastedLineBreaks() {
        val plain = ComposerInput.apply(ComposerText("ab", 1), ComposerText("a\nb", 2))
        assertEquals("a\nb", plain.text)

        // Pasting several lines is not Enter, even inside a list.
        val pasted = ComposerInput.apply(typed("- a"), ComposerText("- a\r\nb\u00A0c", 9))
        assertEquals("- a\nb c", pasted.text)
        assertEquals(7, pasted.selectionStart)
    }

    @Test
    fun linksNeedAWebAddress() {
        assertEquals("https://kurozora.app", ComposerLink.normalize(" kurozora.app "))
        assertEquals("http://example.com/a?b=c", ComposerLink.normalize("http://example.com/a?b=c"))
        assertNull(ComposerLink.normalize("javascript:alert(1)"))
        assertNull(ComposerLink.normalize("not a link"))
        assertNull(ComposerLink.normalize("localhost"))
        assertNull(ComposerLink.normalize("https://a.co/(x)"))
    }

    @Test
    fun stylerFadesMarkersAndStylesTheirContent() {
        val spans = FeedMarkdownStyler.spans("**hi** @kiri")
        assertTrue(EditorSpan(EditorStyle.Marker, 0, 2) in spans)
        assertTrue(EditorSpan(EditorStyle.Bold, 2, 4) in spans)
        assertTrue(EditorSpan(EditorStyle.Marker, 4, 6) in spans)
        assertTrue(EditorSpan(EditorStyle.Mention, 7, 12) in spans)
    }

    @Test
    fun stylerShowsLinkLabelsListsAndLeavesCodeBlocksAlone() {
        val link = FeedMarkdownStyler.spans("[site](https://a.co)")
        assertTrue(EditorSpan(EditorStyle.Link, 1, 5) in link)
        assertTrue(EditorSpan(EditorStyle.Marker, 5, 20) in link)

        val list = FeedMarkdownStyler.spans("- [x] done")
        assertTrue(EditorSpan(EditorStyle.Marker, 0, 6) in list)

        val code = "```\n**not bold**\n```"
        val codeSpans = FeedMarkdownStyler.spans(code)
        assertTrue(EditorSpan(EditorStyle.CodeBlock, 4, 16) in codeSpans)
        assertTrue(codeSpans.none { it.style == EditorStyle.Bold })
    }
}
