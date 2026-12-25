package app.kurozora.core.feed.markdown

/**
 * Whether a message is only emoji, which Discord draws large ("jumbo"). Up to [MAX] of them,
 * typed or as `:code:` glyphs, with nothing else but spaces and line breaks.
 */
object FeedJumboEmoji {

    /** As many as Discord draws large. */
    const val MAX = 27

    /** [isGlyph] tells whether a `:code:` draws as an emoji or sticker; other codes are text. */
    fun isJumbo(tokens: List<FeedInline>, isGlyph: (String) -> Boolean): Boolean {
        var count = 0
        for (token in tokens) {
            count += when (token) {
                is FeedInline.Emoji -> if (isGlyph(token.name)) 1 else return false
                is FeedInline.Text -> emojiCount(token.content) ?: return false
                else -> return false
            }
            if (count > MAX) return false
        }
        return count > 0
    }

    /** How many emoji [text] holds, or null when it holds anything but emoji and white space. */
    fun emojiCount(text: String): Int? {
        var count = 0
        var index = 0
        var joinNext = false
        var openFlag = false
        while (index < text.length) {
            val cp = text.codePointAt(index)
            index += Character.charCount(cp)
            val next = if (index < text.length) text.codePointAt(index) else -1
            when {
                Character.isWhitespace(cp) -> {
                    joinNext = false
                    openFlag = false
                }
                cp == ZWJ -> joinNext = true
                isModifier(cp) -> Unit
                // A flag is two regional letters.
                cp in REGIONAL -> {
                    if (!openFlag && !joinNext) count++
                    openFlag = !openFlag
                    joinNext = false
                }
                // A keycap such as 1️⃣ starts with a plain digit, # or *.
                isEmojiBase(cp) || (isKeycapBase(cp) && (next == 0xFE0F || next == 0x20E3)) -> {
                    // After a ZWJ the emoji joins the one before, as in 👨‍👩‍👧.
                    if (!joinNext) count++
                    joinNext = false
                    openFlag = false
                }
                else -> return null
            }
        }
        return count
    }

    private const val ZWJ = 0x200D
    private val REGIONAL = 0x1F1E6..0x1F1FF

    private fun isKeycapBase(cp: Int): Boolean = cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code

    private fun isModifier(cp: Int): Boolean =
        cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F

    private fun isEmojiBase(cp: Int): Boolean =
        (cp in 0x1F000..0x1FAFF && cp !in REGIONAL) || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2190..0x21FF ||
            cp in 0x2300..0x23FF || cp in 0x2900..0x297F || cp in 0x3030..0x303D || cp == 0x3297 || cp == 0x3299 ||
            cp == 0x00A9 || cp == 0x00AE || cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 ||
            cp in 0x25A0..0x25FF
}
