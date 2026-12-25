package app.kurozora.core.feed

import app.kurozora.core.feed.editing.ComposerFormat
import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.editing.MarkdownEditOps
import app.kurozora.core.feed.markdown.EditorSpan
import app.kurozora.core.feed.markdown.EditorStyle
import app.kurozora.core.feed.markdown.FeedMarkdownStyler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerBlockEditingTest {

    private fun apply(format: ComposerFormat, value: ComposerText) = format.apply(value) { "Column $it" }

    @Test
    fun theHeadingButtonStepsThroughTheSizesAndKeepsTheCaret() {
        var value = ComposerText("hello", 2)
        value = apply(ComposerFormat.Heading, value)
        assertEquals(ComposerText("# hello", 4), value)
        value = apply(ComposerFormat.Heading, value)
        assertEquals(ComposerText("## hello", 5), value)
        value = apply(ComposerFormat.Heading, value)
        assertEquals("### hello", value.text)
        value = apply(ComposerFormat.Heading, value)
        assertEquals(ComposerText("hello", 2), value)
    }

    @Test
    fun quoteAndNumberedListWorkOnEverySelectedLine() {
        val lines = ComposerText("one\ntwo", 0, 7)
        val quoted = apply(ComposerFormat.Quote, lines)
        assertEquals("> one\n> two", quoted.text)
        assertEquals("one\ntwo", apply(ComposerFormat.Quote, quoted).text)

        val numbered = apply(ComposerFormat.NumberedList, ComposerText("- a\nb\nc", 0, 8))
        assertEquals("1. a\n2. b\n3. c", numbered.text)
        assertEquals("a\nb\nc", apply(ComposerFormat.NumberedList, numbered).text)
    }

    @Test
    fun enterGoesOnWithAQuoteAndLeavesItWhenEmpty() {
        val next = MarkdownEditOps.smartNewline(ComposerText("> said"))
        assertEquals(ComposerText("> said\n> "), next)
        assertEquals(ComposerText("> said\n"), MarkdownEditOps.smartNewline(next))
    }

    @Test
    fun theEditorStylesHeadingsSmallPrintAndQuotes() {
        val spans = FeedMarkdownStyler.spans("# Title\n-# small\n> quote\n---")
        assertTrue(EditorSpan(EditorStyle.Heading1, 0, 7) in spans)
        assertTrue(EditorSpan(EditorStyle.Marker, 0, 2) in spans)
        assertTrue(EditorSpan(EditorStyle.Subtext, 8, 16) in spans)
        assertTrue(EditorSpan(EditorStyle.Quote, 17, 24) in spans)
        assertTrue(EditorSpan(EditorStyle.Marker, 25, 28) in spans)
        // A hashtag is not a heading.
        assertTrue(FeedMarkdownStyler.spans("#anime").none { it.style == EditorStyle.Heading1 })
    }
}
