package app.kurozora.core.feed.glyphs

import app.kurozora.core.stickers.KuroChanStickerCatalog

/**
 * An image the composer writes as `:token:`, a sticker or a custom emoji. [imageModel] is what
 * Coil loads; [alt] and [tags] are what search matches, as on kurozora.app.
 */
data class FeedGlyph(
    val token: String,
    val imageModel: String,
    val alt: String,
    val tags: List<String> = emptyList(),
) {
    val markdown: String get() = ":$token:"
}

/** Where the expression panel gets its stickers and custom emoji. */
interface GlyphSource {
    val stickers: List<FeedGlyph>

    /** Server emoji such as the One Piece set; none until the API lists them. */
    val customEmoji: List<FeedGlyph>
}

/**
 * The Kuro-chan stickers bundled with the app. Their tokens, captions and tags are the ones
 * kurozora.app offers, so a sticker posted here shows on the web and the other way round.
 */
object BundledKuroChanGlyphSource : GlyphSource {
    const val TOKEN_PREFIX = "kurochan-"

    override val stickers: List<FeedGlyph> = KuroChanStickerCatalog.stickers.map { sticker ->
        FeedGlyph(
            token = TOKEN_PREFIX + sticker.id,
            imageModel = "file:///android_asset/${KuroChanStickerCatalog.assetPathFor(sticker.fileName)}",
            alt = sticker.accessibilityText,
            tags = sticker.emojis,
        )
    }

    override val customEmoji: List<FeedGlyph> = emptyList()

    private val byToken = stickers.associateBy { it.token }

    fun find(token: String): FeedGlyph? = byToken[token]
}

object GlyphSearch {

    /** The glyphs whose caption, token or a tag contains [query], ignoring case; all when it is blank. */
    fun filter(glyphs: List<FeedGlyph>, query: String): List<FeedGlyph> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return glyphs
        return glyphs.filter { glyph ->
            needle in glyph.alt.lowercase() ||
                needle in glyph.token.lowercase() ||
                glyph.tags.any { needle in it.lowercase() }
        }
    }
}
