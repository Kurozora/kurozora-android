package app.kurozora.core.feed

import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.editing.MarkdownEditOps
import app.kurozora.core.feed.mentions.MentionTrigger
import app.kurozora.core.feed.mentions.MentionTriggerDetector
import app.kurozora.core.feed.mentions.MentionTriggerKind
import app.kurozora.core.feed.poll.PollDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Editing commands, mention triggers and poll rules of the kurozora.app composer. */
class FeedComposerEditingTest {

    private fun caretAtEnd(text: String) = ComposerText(text)
    private fun selectAll(text: String) = ComposerText(text, 0, text.length)

    @Test
    fun wrapWithoutSelectionPutsTheCaretBetweenMarkers() {
        assertEquals(ComposerText("ab****", 4), MarkdownEditOps.wrap(caretAtEnd("ab"), MarkdownEditOps.BOLD))
    }

    @Test
    fun wrapFormatsEachSelectedLine() {
        assertEquals(
            ComposerText("**a**\n**b**", 11),
            MarkdownEditOps.wrap(selectAll("a\nb"), MarkdownEditOps.BOLD),
        )
        assertEquals("x ||y|| z", MarkdownEditOps.wrap(ComposerText("x y z", 2, 3), MarkdownEditOps.SPOILER).text)
    }

    @Test
    fun codeOverSeveralLinesBecomesABlock() {
        assertEquals(
            ComposerText("```\na\nb\n```\n", 11),
            MarkdownEditOps.wrap(selectAll("a\nb"), MarkdownEditOps.CODE),
        )
    }

    @Test
    fun toggleListAddsSwapsAndRemovesMarkers() {
        val listed = MarkdownEditOps.toggleList(selectAll("one\ntwo"), MarkdownEditOps.BULLET_LIST)
        assertEquals("- one\n- two", listed.text)
        assertEquals("one\ntwo", MarkdownEditOps.toggleList(selectAll(listed.text), MarkdownEditOps.BULLET_LIST).text)

        assertEquals("- a", MarkdownEditOps.toggleList(caretAtEnd("1. a"), MarkdownEditOps.BULLET_LIST).text)
        assertEquals("a", MarkdownEditOps.toggleList(caretAtEnd("- [x] a"), MarkdownEditOps.CHECKLIST).text)
        assertEquals("- [ ] a", MarkdownEditOps.toggleList(caretAtEnd("- a"), MarkdownEditOps.CHECKLIST).text)
    }

    @Test
    fun toggleListOnlyTouchesTheCaretLine() {
        val text = "first\nsecond\nthird"
        val caretInSecond = ComposerText(text, 8)
        assertEquals("first\n- second\nthird", MarkdownEditOps.toggleList(caretInSecond, MarkdownEditOps.BULLET_LIST).text)
    }

    @Test
    fun tableTemplateSelectsTheFirstHeading() {
        val empty = MarkdownEditOps.insertTable(ComposerText(""), "Column 1", "Column 2")
        assertEquals("| Column 1 | Column 2 |\n| --- | --- |\n|  |  |\n", empty.text)
        assertEquals(2 to 10, empty.selectionStart to empty.selectionEnd)

        val midLine = MarkdownEditOps.insertTable(caretAtEnd("abc"), "A", "B")
        assertTrue(midLine.text.startsWith("abc\n| A | B |"))
        assertEquals(6 to 7, midLine.selectionStart to midLine.selectionEnd)
    }

    @Test
    fun linksUseTheSelectionOrTheAddressAsLabel() {
        assertEquals("[https://x.co](https://x.co)", MarkdownEditOps.insertLink(ComposerText(""), "https://x.co").text)
        assertEquals("see [this](https://x.co)", MarkdownEditOps.insertLink(ComposerText("see this", 4, 8), "https://x.co").text)
        assertEquals(ComposerText("same"), MarkdownEditOps.insertLink(ComposerText("same"), ""))
    }

    @Test
    fun glyphsAreInsertedAsTokens() {
        assertEquals(ComposerText("hi :kurochan-heart:"), MarkdownEditOps.insertGlyph(caretAtEnd("hi "), "kurochan-heart"))
    }

    @Test
    fun enterContinuesAndEndsLists() {
        assertEquals(ComposerText("- a\n- "), MarkdownEditOps.smartNewline(caretAtEnd("- a")))
        assertEquals(ComposerText("* a\n* "), MarkdownEditOps.smartNewline(caretAtEnd("* a")))
        assertEquals(ComposerText("- [x] a\n- [ ] "), MarkdownEditOps.smartNewline(caretAtEnd("- [x] a")))
        assertEquals(ComposerText("9. a\n10. "), MarkdownEditOps.smartNewline(caretAtEnd("9. a")))
        assertEquals(ComposerText("x\n"), MarkdownEditOps.smartNewline(caretAtEnd("x\n- ")))
        assertEquals(ComposerText("abc\n"), MarkdownEditOps.smartNewline(caretAtEnd("abc")))
        assertEquals(ComposerText("- \nc", 3), MarkdownEditOps.smartNewline(ComposerText("- abc", 2, 4)))
    }

    @Test
    fun mentionTriggersBeforeTheCaret() {
        assertEquals(
            MentionTrigger(MentionTriggerKind.User, "@", "", 3, "ki"),
            MentionTriggerDetector.detect("hi @ki", 6),
        )
        assertEquals(
            MentionTrigger(MentionTriggerKind.Catalog, "[[", "]]", 0, "one piece"),
            MentionTriggerDetector.detect("[[one piece", 11),
        )
        assertEquals(MentionTriggerKind.Catalog, MentionTriggerDetector.detect("『Nar", 4)?.kind)
        assertEquals("》", MentionTriggerDetector.detect("《Nar", 4)?.closer)
        assertEquals(
            MentionTrigger(MentionTriggerKind.Hashtag, "#", "", 0, "アニメ"),
            MentionTriggerDetector.detect("#アニメ", 4),
        )
    }

    @Test
    fun mentionTriggersCloseOnSpacesAndLineBreaks() {
        assertNull(MentionTriggerDetector.detect("@ki ", 4))
        assertNull(MentionTriggerDetector.detect("@ki\n", 4))
        assertEquals("ナル", MentionTriggerDetector.detect("『ナル", 3)?.query)
        assertNull(MentionTriggerDetector.detect("@" + "a".repeat(31), 32))
        assertEquals("ki", MentionTriggerDetector.detect("@kirito", 3)?.query)
    }

    @Test
    fun pickingAMentionReplacesTheQuery() {
        val user = MentionTriggerDetector.detect("hi @ki and", 6)!!
        assertEquals(ComposerText("hi @kirito  and", 11), MarkdownEditOps.insertMention(ComposerText("hi @ki and", 6), user, "kirito"))

        val catalog = MentionTriggerDetector.detect("[[nar", 5)!!
        assertEquals(ComposerText("[[Naruto]] "), MarkdownEditOps.insertMention(caretAtEnd("[[nar"), catalog, "Naruto"))
    }

    @Test
    fun pollDefaultsAndValidation() {
        val empty = PollDraft()
        assertEquals(4, empty.options.size)
        assertEquals(1440, empty.durationMinutes)
        assertFalse(empty.isValid)

        val poll = empty.withOption(0, " <b>Yes</b> ").withOption(1, "No")
        assertEquals(listOf("bYes/b", "No"), poll.cleanOptions)
        assertTrue(poll.isValid)

        val duplicate = poll.withOption(1, "byes/B")
        assertTrue(duplicate.hasDuplicates)
        assertFalse(duplicate.isValid)
    }

    @Test
    fun pollOptionsAndDurationsAreBounded() {
        assertEquals(25, PollDraft().withOption(0, "x".repeat(40)).options[0].length)
        val emojiAtTheCut = "x".repeat(24) + "👍"
        assertEquals("x".repeat(24), PollDraft().withOption(0, emojiAtTheCut).options[0])
        assertEquals(10080, PollDraft().withDuration(10080).durationMinutes)
        assertThrows(IllegalArgumentException::class.java) { PollDraft().withDuration(30) }
    }
}
