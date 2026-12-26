package app.kurozora.core.feed

import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.editing.MarkdownEditOps
import app.kurozora.core.feed.markdown.EditorStyle
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedMarkdownStyler
import app.kurozora.core.feed.markdown.FeedMessageDocument
import app.kurozora.core.feed.mentions.MentionTriggerDetector
import app.kurozora.core.feed.mentions.MentionTriggerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMessageDocumentTest {

    @Test
    fun newlineSeparatedImagesBecomeATiledGalleryAndCapLinkCardsAtTwo() {
        val text = """
            Check these\uFFFC
            https://cdn.example.com/1.png
            https://cdn.example.com/2.avif
            https://cdn.example.com/3.bmp
            https://site1.example.com/a
            https://site2.example.com/b
            https://site3.example.com/c
        """.trimIndent().replace("\\uFFFC", "\uFFFC")

        val doc = FeedMessageDocument.parse(text)
        assertEquals(
            listOf("https://cdn.example.com/1.png", "https://cdn.example.com/2.avif", "https://cdn.example.com/3.bmp"),
            doc.galleryUrls,
        )
        assertTrue(doc.singleMediaUrls.isEmpty())
        assertEquals(
            listOf("https://site1.example.com/a", "https://site2.example.com/b"),
            doc.linkPreviewUrls,
        )
        assertTrue(doc.displayText.contains("Check these"))
        assertTrue('\uFFFC' !in doc.displayText)
        assertTrue(FeedMarkdownParser.isImageUrl("https://cdn.example.com/pic.avif"))
        assertTrue(FeedMarkdownParser.isImageUrl("https://cdn.example.com/pic.bmp"))
    }

    @Test
    fun spoilerUrlsProduceNoCardsAndMaskPlainText() {
        val doc = FeedMessageDocument.parse("Look ||https://secret.example.com/spoiler.png|| ok")
        assertTrue(doc.galleryUrls.isEmpty())
        assertTrue(doc.singleMediaUrls.isEmpty())
        assertTrue(doc.linkPreviewUrls.isEmpty())
        assertTrue(!doc.plainText.contains("secret.example.com"))
    }

    @Test
    fun unclosedCodeFenceStylesRemainingTextAsCodeBlock() {
        val text = "```\nval x = **bold**"
        val spans = FeedMarkdownStyler.spans(text)
        assertTrue(spans.any { it.style == EditorStyle.CodeBlock && it.start == 4 && it.end == text.length })
        assertTrue(spans.none { it.style == EditorStyle.Bold })
    }

    @Test
    fun mentionDetectorSupportsUnicodeCatalogTitlesAndIgnoresEmails() {
        val jp = MentionTriggerDetector.detect("『進撃の巨人", 7)
        assertEquals(MentionTriggerKind.Catalog, jp?.kind)
        assertEquals("進撃の巨人", jp?.query)

        val punct = MentionTriggerDetector.detect("[[Steins;Gate: 0", 16)
        assertEquals(MentionTriggerKind.Catalog, punct?.kind)
        assertEquals("Steins;Gate: 0", punct?.query)

        assertNull(MentionTriggerDetector.detect("mail@gmail", 10))
        val realMention = MentionTriggerDetector.detect("hi @kirito", 10)
        assertEquals(MentionTriggerKind.User, realMention?.kind)
        assertEquals("kirito", realMention?.query)
    }

    @Test
    fun editingOpsPreserveListCaretEscapeLinkBracketAndExitBareQuote() {
        val toggled = MarkdownEditOps.toggleList(ComposerText("alpha beta", 5, 5), MarkdownEditOps.BULLET_LIST)
        assertEquals("- alpha beta", toggled.text)
        assertEquals(7, toggled.selectionStart)

        val linked = MarkdownEditOps.insertLink(ComposerText(""), "https://kurozora.app", "a]b")
        assertEquals("[a\\]b](https://kurozora.app)", linked.text)

        val exited = MarkdownEditOps.smartNewline(ComposerText(">", 1, 1))
        assertEquals("", exited.text)
    }
}
