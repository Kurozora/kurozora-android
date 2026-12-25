package app.kurozora.core.feed

import app.kurozora.core.feed.gifs.GifSource
import app.kurozora.core.feed.gifs.UnavailableGifSource
import app.kurozora.core.feed.glyphs.BundledKuroChanGlyphSource
import app.kurozora.core.feed.glyphs.EmojiCategoryId
import app.kurozora.core.feed.glyphs.GlyphSearch
import app.kurozora.core.feed.glyphs.RecentGlyphStore
import app.kurozora.core.feed.glyphs.UnicodeEmojiCatalog
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedExpressionCatalogTest {

    @Test
    fun emojiCatalogMatchesTheWebPicker() {
        val counts = UnicodeEmojiCatalog.categories.associate { it.id to it.emoji.size }
        assertEquals(
            mapOf(
                EmojiCategoryId.Smileys to 75,
                EmojiCategoryId.Gestures to 29,
                EmojiCategoryId.Hearts to 19,
                EmojiCategoryId.Animals to 40,
                EmojiCategoryId.Food to 40,
                EmojiCategoryId.Activities to 25,
                EmojiCategoryId.Symbols to 29,
            ),
            counts,
        )
        assertEquals(EmojiCategoryId.entries.toList(), UnicodeEmojiCatalog.categories.map { it.id })
    }

    @Test
    fun emojiSearchMatchesNamesIgnoringCaseAndDropsEmptyCategories() {
        assertEquals(UnicodeEmojiCatalog.categories, UnicodeEmojiCatalog.search("  "))

        val hearts = UnicodeEmojiCatalog.search("HEART")
        assertEquals(listOf(EmojiCategoryId.Smileys, EmojiCategoryId.Hearts), hearts.map { it.id })
        assertEquals(listOf("😍", "🥰", "😘"), hearts.first().emoji.map { it.character })

        // A query matches inside a name, across categories.
        assertEquals(listOf("🥳", "🎉"), UnicodeEmojiCatalog.search("part").flatMap { c -> c.emoji.map { it.character } })

        assertTrue(UnicodeEmojiCatalog.search("no such emoji").isEmpty())
    }

    @Test
    fun bundledStickersUseTheWebTokensAndExistInAssets() {
        val stickers = BundledKuroChanGlyphSource.stickers
        assertEquals(24, stickers.size)
        assertEquals("kurochan-heart", stickers.first().token)
        assertEquals(":kurochan-wow:", stickers.last().markdown)
        assertTrue(BundledKuroChanGlyphSource.customEmoji.isEmpty())

        val assets = File("src/main/assets").takeIf { it.isDirectory } ?: File("app/src/main/assets")
        stickers.forEach { sticker ->
            val path = sticker.imageModel.removePrefix("file:///android_asset/")
            assertTrue("missing $path", File(assets, path).isFile)
        }
    }

    @Test
    fun stickerSearchLooksAtCaptionTokenAndEmojiTags() {
        val stickers = BundledKuroChanGlyphSource.stickers
        assertEquals(stickers, GlyphSearch.filter(stickers, ""))
        assertEquals(listOf("kurochan-heart"), GlyphSearch.filter(stickers, "red HEART").map { it.token })
        assertEquals(listOf("kurochan-heart", "kurochan-kawaii"), GlyphSearch.filter(stickers, "🥰").map { it.token })
        assertEquals(listOf("kurochan-good-night"), GlyphSearch.filter(stickers, "good-night").map { it.token })
        assertTrue(GlyphSearch.filter(stickers, "zzz-nothing").isEmpty())
    }

    @Test
    fun recentGlyphsKeepTheNewestFirstWithoutRepeats() {
        var saved: String? = null
        val store = RecentGlyphStore({ saved }, { saved = it }, limit = 3)

        assertEquals(emptyList<String>(), store.recent())
        store.record("👋")
        store.record(":kurochan-heart:")
        store.record("🔥")
        assertEquals(listOf("👋", "🔥", ":kurochan-heart:"), store.record("👋"))
        assertEquals(listOf("💯", "👋", "🔥"), store.record("💯"))
        assertEquals(listOf("💯", "👋", "🔥"), store.record("  "))

        saved = "not json"
        assertEquals(emptyList<String>(), store.recent())

        assertTrue(RecentGlyphStore.isGlyphToken(":kurochan-heart:"))
        assertFalse(RecentGlyphStore.isGlyphToken("👋"))
        assertFalse(RecentGlyphStore.isGlyphToken("::"))
    }

    @Test
    fun gifsAreHonestlyUnavailable() = runBlocking {
        assertFalse(UnavailableGifSource.isAvailable)
        assertTrue(UnavailableGifSource.search("hug", 1).gifs.isEmpty())
        assertFalse(UnavailableGifSource.trending(1).hasMore)
        assertEquals(8, GifSource.categories.size)
        assertEquals(4, GifSource.MAX_PER_POST)
    }
}
