package app.kurozora.core.feed.markdown

import app.kurozora.core.feed.glyphs.UnicodeEmojiCatalog

/**
 * A message as plain text, for the places that show a short summary, such as a quoted post:
 * markers removed, spoilers masked, list items bulleted and table cells run together.
 */
object FeedMarkdownPlainText {

    const val SPOILER_MASK = "▒▒▒"

    fun of(text: String, spoilerMask: String = SPOILER_MASK): String =
        ofTokens(FeedMarkdownParser.parseBlocks(text), spoilerMask)

    /** Renders pre-parsed block/inline tokens as plain text, avoiding a second parse pass. */
    fun ofTokens(tokens: List<FeedToken>, spoilerMask: String = SPOILER_MASK): String {
        val out = StringBuilder()
        tokens.forEach { token ->
            when (token) {
                is FeedInline -> out.appendInline(token, spoilerMask)
                is FeedBlock -> {
                    if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
                    out.appendBlock(token, spoilerMask)
                    out.append('\n')
                }
            }
        }
        return out.toString().replace(extraBreaks, "\n\n").trim()
    }

    private val extraBreaks = Regex("\n{3,}")

    /** Inline tokens as text, with each spoiler as [spoilerMask], such as for what TalkBack reads. */
    fun ofInline(tokens: List<FeedInline>, spoilerMask: String = SPOILER_MASK): String =
        buildString { tokens.forEach { appendInline(it, spoilerMask) } }

    private fun StringBuilder.appendBlock(block: FeedBlock, mask: String) {
        when (block) {
            is FeedBlock.CodeBlock -> append(block.content.trimEnd())
            is FeedBlock.ListBlock -> block.items.forEachIndexed { index, item ->
                if (index > 0) append('\n')
                append(
                    when {
                        item.checked == true -> "☑ "
                        item.checked == false -> "☐ "
                        block.isOrdered -> "${block.startNumber + index}. "
                        else -> "• "
                    }
                )
                item.content.forEach { appendInline(it, mask) }
            }
            is FeedBlock.Table -> (listOf(block.header) + block.rows).forEachIndexed { index, row ->
                if (index > 0) append('\n')
                row.forEachIndexed { column, cell ->
                    if (column > 0) append(" · ")
                    cell.forEach { appendInline(it, mask) }
                }
            }
            is FeedBlock.Gallery -> Unit
            is FeedBlock.Heading -> block.content.forEach { appendInline(it, mask) }
            is FeedBlock.Subtext -> block.content.forEach { appendInline(it, mask) }
            is FeedBlock.Quote -> {
                append("“")
                block.lines.forEachIndexed { index, line ->
                    if (index > 0) append('\n')
                    line.forEach { appendInline(it, mask) }
                }
                append("”")
            }
            FeedBlock.Rule -> Unit
        }
    }

    private fun StringBuilder.appendInline(token: FeedInline, mask: String) {
        when (token) {
            is FeedInline.Text -> append(token.content)
            is FeedInline.Styled ->
                if (token.style == FeedInlineStyle.Spoiler) append(mask) else token.children.forEach { appendInline(it, mask) }
            is FeedInline.Code -> token.children.forEach { appendInline(it, mask) }
            is FeedInline.Emoji -> append(UnicodeEmojiCatalog.byCode(token.name)?.character ?: ":${token.name}:")
            is FeedInline.CandidateMention -> append(token.content)
            is FeedInline.Link -> token.label.forEach { appendInline(it, mask) }
            is FeedInline.Url -> append(token.url.removePrefix(token.scheme))
            is FeedInline.Mention -> append("@${token.username}")
            is FeedInline.Hashtag -> append("#${token.tag}")
        }
    }
}
