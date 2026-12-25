package app.kurozora.core.feed

import app.kurozora.core.feed.markdown.FeedInline
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.feed.markdown.FeedMarkdownUrls
import app.kurozora.ui.components.messages.parseFeedMessageContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedSpoilerPrivacyTest {

    @Test
    fun anAddressInsideASpoilerOrCodeGetsNoCard() {
        val hidden = parseFeedMessageContent("the ending ||https://media.tenor.com/end.gif|| wow")
        assertTrue(hidden.attachmentUrls.isEmpty())

        val linked = parseFeedMessageContent("look ||[here](https://example.com/secret)||")
        assertTrue(linked.attachmentUrls.isEmpty())

        val code = parseFeedMessageContent("```\nhttps://example.com/a.png\n```\n`https://example.com/b.png`")
        assertTrue(code.attachmentUrls.isEmpty())
        // The code block keeps its line: only pictures that get a card leave the text.
        assertTrue(code.displayText.contains("https://example.com/a.png"))
    }

    @Test
    fun openAddressesStillGetCards() {
        val parsed = parseFeedMessageContent("see https://example.com/page and [this](https://example.org/x) and ||not https://example.net||")
        assertEquals(listOf("https://example.com/page", "https://example.org/x"), parsed.attachmentUrls)

        // The parser stops at "(", the card scan does not: both are the same visible address.
        val wiki = parseFeedMessageContent("https://en.wikipedia.org/wiki/Frieren_(manga)")
        assertEquals(listOf("https://en.wikipedia.org/wiki/Frieren_(manga)"), wiki.attachmentUrls)

        // A longer hidden address that starts like a visible one stays hidden.
        val prefix = parseFeedMessageContent("https://example.com ||https://example.com/end.gif||")
        assertEquals(listOf("https://example.com"), prefix.attachmentUrls)
    }

    @Test
    fun picturesTheBodyDrawsAsAGalleryGetNoSecondCard() {
        val sameLine = parseFeedMessageContent("https://example.com/1.png https://example.com/2.png")
        assertTrue(sameLine.attachmentUrls.isEmpty())
        assertEquals(listOf("https://example.com/1.png", "https://example.com/2.png"), FeedMarkdownUrls.of(sameLine.displayText).drawn)

        // One picture a line leaves the text and shows as cards, as before.
        val ownLines = parseFeedMessageContent("https://example.com/1.png\nhttps://example.com/2.png")
        assertEquals(2, ownLines.attachmentUrls.size)
    }

    @Test
    fun aCapitalizedSchemeIsStillALink() {
        val tokens = FeedMarkdownParser.parseInline("Https://kurozora.app/anime")
        val url = tokens.single() as FeedInline.Url
        assertEquals("Https://kurozora.app/anime", url.url)
        assertEquals("Https://", url.scheme)
        assertEquals(listOf("https://kurozora.app/anime"), parseFeedMessageContent("Https://kurozora.app/anime").attachmentUrls)
    }

    @Test
    fun whatGoesToTheTranslatorHasSpoilersMasked() {
        val text = FeedMarkdownPlainText.of("**Great** episode, ||she dies|| at the end")
        assertFalse(text.contains("she dies"))
        assertEquals("Great episode, ${FeedMarkdownPlainText.SPOILER_MASK} at the end", text)
    }
}
