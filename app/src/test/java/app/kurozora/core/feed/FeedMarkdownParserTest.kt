package app.kurozora.core.feed

import app.kurozora.core.feed.markdown.FeedBlock
import app.kurozora.core.feed.markdown.FeedCharCounter
import app.kurozora.core.feed.markdown.FeedInline
import app.kurozora.core.feed.markdown.FeedInlineStyle
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedTableAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Expected values were taken by running the same inputs through `window.markdown` on
 * kurozora.app/feed (2026-12-25), so these tests pin Android to the web's behaviour.
 */
class FeedMarkdownParserTest {

    private fun inline(text: String) = FeedMarkdownParser.parseInline(text)

    @Test
    fun inlineTokensCarryOffsetsIntoTheInput() {
        assertEquals(
            listOf(
                FeedInline.Styled(FeedInlineStyle.Bold, "**", listOf(FeedInline.Text("ab", 2, 4)), 0, 6),
                FeedInline.Text(" ", 6, 7),
                FeedInline.Mention("kirito", listOf(FeedInline.Text("kirito", 8, 14)), 7, 14),
            ),
            inline("**ab** @kirito"),
        )
    }

    @Test
    fun everyInlineStyleAndItsMarker() {
        val cases = mapOf(
            "**a**" to (FeedInlineStyle.Bold to "**"),
            "*a*" to (FeedInlineStyle.Italic to "*"),
            "_a_" to (FeedInlineStyle.Italic to "_"),
            "__a__" to (FeedInlineStyle.Underline to "__"),
            "~~a~~" to (FeedInlineStyle.Strikethrough to "~~"),
            "==a==" to (FeedInlineStyle.Highlight to "=="),
            "||a||" to (FeedInlineStyle.Spoiler to "||"),
            "^a^" to (FeedInlineStyle.Superscript to "^"),
            "~a~" to (FeedInlineStyle.Subscript to "~"),
        )
        for ((text, expected) in cases) {
            val token = inline(text).single() as FeedInline.Styled
            assertEquals(text, expected, token.style to token.marker)
            assertEquals(text, listOf(FeedInline.Text("a", expected.second.length, expected.second.length + 1)), token.children)
        }
    }

    @Test
    fun stylesNestAndNeverSpanLines() {
        val bold = inline("**a _b_**").single() as FeedInline.Styled
        assertEquals(FeedInlineStyle.Italic, (bold.children[1] as FeedInline.Styled).style)
        assertTrue(inline("**a\nb**").none { it is FeedInline.Styled })
        assertTrue(inline("**").all { it is FeedInline.Text })
    }

    @Test
    fun escapedCharactersAreLiteral() {
        assertEquals(
            listOf(
                FeedInline.Text("*", 0, 2, isEscaped = true),
                FeedInline.Text("x", 2, 3),
                FeedInline.Text("*", 3, 5, isEscaped = true),
            ),
            inline("\\*x\\*"),
        )
    }

    @Test
    fun nothingIsFormattedInsideCode() {
        val code = inline("`**a** @b`").single() as FeedInline.Code
        assertTrue(code.children.all { it is FeedInline.Text })
        assertEquals("**a** @b", code.children.joinToString("") { (it as FeedInline.Text).content })
    }

    @Test
    fun glyphTokensNeedAValidName() {
        assertEquals(listOf(FeedInline.Emoji("kurochan-heart", 0, 16)), inline(":kurochan-heart:"))
        assertTrue(inline(":not valid:").none { it is FeedInline.Emoji })
        assertTrue(inline("::").none { it is FeedInline.Emoji })
    }

    @Test
    fun catalogTagsLinksUrlsAndHashtags() {
        assertEquals(listOf(FeedInline.CandidateMention("[[", "Naruto", "]]", 0, 10)), inline("[[Naruto]]"))
        assertEquals(listOf(FeedInline.CandidateMention("『", "One Piece", "』", 0, 11)), inline("『One Piece』"))
        assertEquals(listOf(FeedInline.CandidateMention("[[", "ab", "", 0, 4)), inline("[[ab"))

        val link = inline("[a](b)").single() as FeedInline.Link
        assertEquals("b", link.rawHref)
        assertEquals(listOf(FeedInline.Text("a", 1, 2)), link.label)

        val url = inline("https://kurozora.app/x").single() as FeedInline.Url
        assertEquals("https://kurozora.app/x", url.url)
        assertEquals("https://", url.scheme)

        val hashtag = inline("#anime-2026").single() as FeedInline.Hashtag
        assertEquals("anime-2026", hashtag.tag)
    }

    @Test
    fun underscoresInAddressesStayLiteral() {
        // Diverges intentionally from the web's buggy URL pass so `_` never breaks URLs or counts.
        val url = inline("https://a.com/x_y_z.png").single() as FeedInline.Url
        assertFalse(url.children.any { it is FeedInline.Styled && it.style == FeedInlineStyle.Italic })
        assertEquals("https://a.com/x_y_z.png", url.url)
    }

    @Test
    fun anUnclosedFenceIsReadInline() {
        val tokens = FeedMarkdownParser.parseBlocks("```\nno close")
        assertEquals(FeedInline.Code(emptyList(), 0, 2), tokens[0])
        assertEquals("`\nno close", (tokens[1] as FeedInline.Text).content)
    }

    @Test
    fun codeBlocksKeepTheirContentVerbatim() {
        val tokens = FeedMarkdownParser.parseBlocks("before\r\n```kotlin\nval x = **1**\n```\nafter")
        assertEquals(3, tokens.size)
        assertEquals(FeedBlock.CodeBlock("val x = **1**"), tokens[1])
        assertEquals("after", (tokens[2] as FeedInline.Text).content)
    }

    @Test
    fun listsChecklistsAndOrderedLists() {
        val tokens = FeedMarkdownParser.parseBlocks("intro\n\n- a\n- [x] done\n- [ ] todo\n1. one\n\nend")
        assertEquals("intro", (tokens[0] as FeedInline.Text).content)

        val bullets = tokens[1] as FeedBlock.ListBlock
        assertFalse(bullets.isOrdered)
        assertEquals(listOf(null, true, false), bullets.items.map { it.checked })
        assertEquals(listOf(FeedInline.Text("done", 0, 4)), bullets.items[1].content)

        val numbered = tokens[2] as FeedBlock.ListBlock
        assertTrue(numbered.isOrdered)
        assertEquals(1, numbered.items.size)
        assertEquals("end", (tokens[3] as FeedInline.Text).content)

        val fromThree = FeedMarkdownParser.parseBlocks("3. c\n4. d").single() as FeedBlock.ListBlock
        assertEquals(3, fromThree.startNumber)
        assertEquals(2, fromThree.items.size)
    }

    @Test
    fun tablesFollowTheHeaderWidth() {
        val table = FeedMarkdownParser.parseBlocks("| A | B | C |\n| :-- | :-: | --: |\n| 1 | 2 |\n| x | y | z | extra")
            .single() as FeedBlock.Table
        assertEquals(listOf(FeedTableAlignment.Left, FeedTableAlignment.Center, FeedTableAlignment.Right), table.alignments)
        assertEquals(2, table.rows.size)
        assertEquals(emptyList<FeedInline>(), table.rows[0][2])
        assertEquals(3, table.rows[1].size)
        assertEquals(listOf(FeedInline.Text("z", 0, 1)), table.rows[1][2])
    }

    @Test
    fun twoToFourImagesBecomeAGallery() {
        assertEquals(
            listOf(FeedBlock.Gallery(listOf("https://a.com/1.gif", "https://a.com/2.png"))),
            FeedMarkdownParser.parseBlocks("https://a.com/1.gif\nhttps://a.com/2.png"),
        )

        val single = FeedMarkdownParser.parseBlocks("look https://a.com/1.gif")
        assertTrue(single.none { it is FeedBlock.Gallery })

        val five = (1..5).joinToString(" ") { "https://a.com/$it.gif" }
        val tokens = FeedMarkdownParser.parseBlocks(five)
        assertTrue(tokens.none { it is FeedBlock.Gallery })
        assertEquals(5, tokens.count { it is FeedInline.Url })
    }

    @Test
    fun imageAddressDetection() {
        assertTrue(FeedMarkdownParser.isImageUrl("https://a.com/x.JPEG?size=2"))
        assertTrue(FeedMarkdownParser.isImageUrl("https://a.com/x.webp"))
        assertFalse(FeedMarkdownParser.isImageUrl("https://a.com/x.mp4"))
    }

    @Test
    fun characterCountsMatchTheWebEditor() {
        val web = mapOf(
            "#anime" to 5,
            "**ab**" to 2,
            "**unclosed" to 10,
            ":kurochan-heart:" to 1,
            ":not valid:" to 11,
            "==hi== ^up^ ~down~ ~~gone~~" to 15,
            "@kirito hi" to 9,
            "[[Naruto]] ok" to 3,
            "[[ab" to 0,
            "[label](https://x.co)" to 9,
            "\\*not italic\\*" to 12,
            "__under__ _it_ *it*" to 11,
            "`code`" to 4,
            "a ** b" to 6,
            "a\nb\r\nc" to 3,
            "hello world" to 11,
            "https://a.com/x_y_z.png" to 15,
            "https://kurozora.app/x" to 14,
            "x:smile:y" to 3,
            "||spoiler||" to 7,
            "ğüşİ" to 4,
            "『Naruto』" to 0,
            "👍" to 2,
            "👨‍👩‍👧" to 8,
        )
        for ((text, expected) in web) {
            assertEquals(text, expected, FeedCharCounter.count(text))
        }
    }

    @Test
    fun overflowStartsAtTheFirstCharacterPastTheLimit() {
        assertEquals(5, FeedCharCounter.overflowStart("ab**cd**ef", 3))
        assertNull(FeedCharCounter.overflowStart("ab**cd**ef", 6))
        assertEquals(3, FeedCharCounter.overflowStart(":a::b:", 1))
        assertEquals(2, FeedCharCounter.overflowStart("\\**x", 1))
    }

    @Test
    fun headingsSmallPrintQuotesAndRulesAreBlocks() {
        val tokens = FeedMarkdownParser.parseBlocks("# Big\n### Small **bold**\n-# fine print\n> one\n>two\nafter\n---\n#anime")
        assertEquals(1, (tokens[0] as FeedBlock.Heading).level)
        val third = tokens[1] as FeedBlock.Heading
        assertEquals(3, third.level)
        assertTrue(third.content.any { it is FeedInline.Styled && it.style == FeedInlineStyle.Bold })
        assertTrue(tokens[2] is FeedBlock.Subtext)
        assertEquals(2, (tokens[3] as FeedBlock.Quote).lines.size)
        assertEquals("after", (tokens[4] as FeedInline.Text).content)
        assertEquals(FeedBlock.Rule, tokens[5])
        // A hashtag at the start of a line is not a heading: a heading needs a space after its #.
        assertTrue(tokens[6] is FeedInline.Hashtag)
    }

    @Test
    fun aListItemDashIsNotSmallPrintAndFourHashesAreText() {
        assertTrue(FeedMarkdownParser.parseBlocks("- item").single() is FeedBlock.ListBlock)
        assertTrue(FeedMarkdownParser.parseBlocks("#### four").none { it is FeedBlock.Heading })
    }
}
