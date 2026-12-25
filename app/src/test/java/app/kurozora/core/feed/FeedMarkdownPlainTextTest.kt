package app.kurozora.core.feed

import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedMarkdownPlainTextTest {

    @Test
    fun markersGoAndSpoilersStayHidden() {
        assertEquals(
            "Frieren is great, the ending ${FeedMarkdownPlainText.SPOILER_MASK} code",
            FeedMarkdownPlainText.of("**Frieren** is _great_, the ending ||she leaves|| `code`"),
        )
        assertEquals("read this @kirito #anime", FeedMarkdownPlainText.of("[read this](https://kurozora.app) @kirito #anime"))
    }

    @Test
    fun plainMessagesStayAsTheyAre() {
        val text = "The Kurozora app update is out now! 🚀\n\nUpdate your app to get access to all the new features."
        assertEquals(text, FeedMarkdownPlainText.of(text))
    }

    @Test
    fun blocksBecomeLines() {
        assertEquals(
            "Top picks:\n1. Frieren\n2. Bocchi\n☑ done\nafter",
            FeedMarkdownPlainText.of("Top picks:\n1. Frieren\n2. Bocchi\n\n- [x] done\n\nafter"),
        )
        assertEquals("Name · Score\nFrieren · 10", FeedMarkdownPlainText.of("| Name | Score |\n| --- | --- |\n| Frieren | 10 |"))
    }

    @Test
    fun whatTalkBackHearsNeverIncludesAHiddenSpoiler() {
        val tokens = FeedMarkdownParser.parseInline("the ending ||she leaves|| hurts")
        assertEquals("the ending [Spoiler] hurts", FeedMarkdownPlainText.ofInline(tokens, "[Spoiler]"))
        assertEquals("a [Spoiler]", FeedMarkdownPlainText.of("a ||b||", spoilerMask = "[Spoiler]"))
    }
}
