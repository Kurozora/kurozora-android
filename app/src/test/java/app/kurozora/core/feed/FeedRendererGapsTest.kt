package app.kurozora.core.feed

import app.kurozora.core.feed.glyphs.UnicodeEmojiCatalog
import app.kurozora.core.feed.markdown.FeedJumboEmoji
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.DeepLinkRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRendererGapsTest {

    @Test
    fun emojiCodesFindTheirEmoji() {
        assertEquals("😄", UnicodeEmojiCatalog.byCode("smile")?.character)
        assertEquals("👍", UnicodeEmojiCatalog.byCode("thumbs_up")?.character)
        assertEquals("👍", UnicodeEmojiCatalog.byCode("Thumbs-Up")?.character)
        assertNull(UnicodeEmojiCatalog.byCode("kurochan-heart"))
        assertEquals("hot 🔥 :server-glyph:", FeedMarkdownPlainText.of("hot :fire: :server-glyph:"))
    }

    @Test
    fun emojiAloneIsJumboUpToTwentySeven() {
        val glyphs = setOf("fire", "kurochan-heart")
        fun jumbo(text: String) = FeedJumboEmoji.isJumbo(FeedMarkdownParser.parseInline(text)) { it in glyphs }

        assertTrue(jumbo("😂"))
        assertTrue(jumbo("😂 🔥\n👍🏽"))
        assertTrue(jumbo(":fire: :kurochan-heart:"))
        assertTrue(jumbo("👨‍👩‍👧 🇹🇷 1️⃣ ❤️"))
        assertTrue(jumbo("😂".repeat(FeedJumboEmoji.MAX)))

        assertFalse(jumbo("😂".repeat(FeedJumboEmoji.MAX + 1)))
        assertFalse(jumbo("lol 😂"))
        assertFalse(jumbo(":unknown:"))
        assertFalse(jumbo("**😂**"))
        assertFalse(jumbo("1"))
        assertFalse(jumbo("   "))
    }

    @Test
    fun aJoinedFamilyAndAFlagCountOnce() {
        assertEquals(1, FeedJumboEmoji.emojiCount("👨‍👩‍👧"))
        assertEquals(2, FeedJumboEmoji.emojiCount("🇹🇷🇯🇵"))
        assertEquals(1, FeedJumboEmoji.emojiCount("👍🏽"))
    }

    @Test
    fun tagsOpenTheAppsSearch() {
        val bus = DeepLinkBus()
        bus.emitSearch("sousou no frieren")
        assertEquals("/search?q=sousou+no+frieren", (bus.pending.value as DeepLinkRequest.InternalRoute).route)
        bus.emitSearch("アニメ")
        assertEquals("/search?q=%E3%82%A2%E3%83%8B%E3%83%A1", (bus.pending.value as DeepLinkRequest.InternalRoute).route)
    }
}
