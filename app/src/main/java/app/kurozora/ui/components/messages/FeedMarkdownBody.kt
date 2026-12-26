package app.kurozora.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.markdown.EditorStyle
import app.kurozora.core.feed.markdown.FeedBlock
import app.kurozora.core.feed.markdown.FeedBodyTypography
import app.kurozora.core.feed.markdown.FeedInline
import app.kurozora.core.feed.markdown.FeedInlineStyle
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.feed.markdown.FeedMessageDocument
import app.kurozora.core.feed.markdown.FeedJumboEmoji
import app.kurozora.core.feed.glyphs.UnicodeEmojiCatalog
import androidx.compose.foundation.clickable
import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import app.kurozora.core.feed.markdown.FeedTableAlignment
import app.kurozora.core.stickers.KuroChanStickerCatalog
import app.kurozora.ui.screens.feed.compose.components.editorSpanStyle
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

private const val STICKER_PREFIX = "kurochan-"

/**
 * Where taps on a message go; null leaves the tapped thing as styled text. [onOpenHashtag] gets
 * the tag without its `#`, [onOpenTag] the words of a catalog tag, and [onOpenImages] a
 * gallery's addresses with the index of the tapped one.
 */
class FeedMarkdownLinks(
    val onOpenUrl: (String) -> Unit,
    val onOpenMention: (String) -> Unit,
    val onOpenHashtag: ((String) -> Unit)? = null,
    val onOpenTag: ((String) -> Unit)? = null,
    val onOpenImages: ((List<String>, Int) -> Unit)? = null,
)

/**
 * A feed message with its formatting applied and markers gone: Kuro-chan stickers as pictures,
 * each spoiler hidden until tapped, headings, small print, quotes, rules, lists, tables and code. The composer's preview and
 * the feed both use it, so a post looks the same before and after it is sent.
 *
 * Other `:token:` glyphs, whose pictures live on the server, keep their name, and catalog tags
 * stay tinted text: the API does not say which item a tag points to.
 */
@Composable
fun FeedMarkdownBody(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = FeedBodyTypography.fontSize,
    lineHeight: TextUnit = FeedBodyTypography.lineHeight,
    links: FeedMarkdownLinks? = null,
    messageKey: Any = text,
    isSelectable: Boolean = false,
) {
    val blocks = remember(text) { groupBlocks(text) }
    FeedMarkdownBody(
        blocks = blocks,
        stateKey = "$messageKey:$text",
        modifier = modifier,
        fontSize = fontSize,
        lineHeight = lineHeight,
        links = links,
        isSelectable = isSelectable,
    )
}

/**
 * Renders pre-parsed [blocks] from [FeedMessageDocument] so callers never parse a message twice.
 * Discord-style `# Heading`, `-# Subtext`, `> Quote`, `--- Rule` and jumbo emoji stay enabled
 * on Android by product decision (K1).
 */
@Composable
fun FeedMarkdownBody(
    blocks: List<Any>,
    stateKey: Any,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = FeedBodyTypography.fontSize,
    lineHeight: TextUnit = FeedBodyTypography.lineHeight,
    links: FeedMarkdownLinks? = null,
    isSelectable: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    // Each spoiler opens on its own and stays open, keyed per message so identical posts stay independent.
    var revealed by rememberSaveable(stateKey, stateSaver = revealedSaver) { mutableStateOf(emptySet<String>()) }
    val style = BodyStyle(fontSize, lineHeight, revealed, { keys -> revealed = revealed + keys }, links)

    val content: @Composable () -> Unit = {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEachIndexed { blockIndex, block ->
                val scope = "$blockIndex"
                @Suppress("UNCHECKED_CAST")
                when (block) {
                    is List<*> -> {
                        val tokens = block as List<FeedInline>
                        // A message of emoji alone is drawn large, as on Discord (K1).
                        val jumbo = remember(tokens, blocks.size) { blocks.size == 1 && FeedJumboEmoji.isJumbo(tokens, ::isGlyph) }
                        if (jumbo) {
                            InlineParagraph(tokens, style, scope, fontSize = fontSize * 2.6f, lineHeight = fontSize * 3.2f, stickerEm = 1.4f)
                        } else {
                            InlineParagraph(tokens, style, scope)
                        }
                    }
                    is FeedBlock.Heading -> InlineParagraph(
                        tokens = block.content,
                        style = style,
                        scope = scope,
                        fontSize = fontSize * headingScale(block.level),
                        lineHeight = lineHeight * headingScale(block.level),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    is FeedBlock.Subtext -> InlineParagraph(
                        tokens = block.content,
                        style = style,
                        scope = scope,
                        fontSize = fontSize * 0.8f,
                        lineHeight = lineHeight * 0.8f,
                        color = colors.textSecondary,
                    )
                    is FeedBlock.Quote -> Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        Spacer(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.textSecondary.copy(alpha = 0.5f)),
                        )
                        Column(
                            modifier = Modifier.padding(start = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            block.lines.forEachIndexed { line, tokens ->
                                InlineParagraph(tokens, style, "$scope/$line")
                            }
                        }
                    }
                    FeedBlock.Rule -> HorizontalDivider(color = colors.borderPrimary, modifier = Modifier.padding(vertical = 4.dp))
                    is FeedBlock.CodeBlock -> Text(
                        text = block.content,
                        color = colors.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.bgSecondary)
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                    is FeedBlock.ListBlock -> ListBody(block, style, scope)
                    is FeedBlock.Table -> TableBody(block, style, scope)
                    is FeedBlock.Gallery -> {
                        val open = links?.onOpenImages
                        FeedMediaGrid(
                            items = block.urls.map { FeedMediaItem(model = it) },
                            onOpen = open?.let { handler -> { index -> handler(block.urls, index) } },
                        )
                    }
                }
            }
        }
    }
    if (isSelectable) {
        SelectionContainer { content() }
    } else {
        content()
    }
}

private class BodyStyle(
    val fontSize: TextUnit,
    val lineHeight: TextUnit,
    /** Keys of the spoilers opened so far: see [spoilerKey]. */
    val revealed: Set<String>,
    val onReveal: (Collection<String>) -> Unit,
    val links: FeedMarkdownLinks?,
)

private fun headingScale(level: Int): Float = when (level) {
    1 -> 1.5f
    2 -> 1.3f
    else -> 1.15f
}

/** Names one spoiler: where its paragraph sits in the message, and where it starts in that paragraph. */
private fun spoilerKey(scope: String, token: FeedInline.Styled): String = "$scope@${token.start}"

private val revealedSaver = Saver<Set<String>, String>(
    save = { it.joinToString("\n") },
    restore = { saved -> saved.split("\n").filter { it.isNotEmpty() }.toSet() },
)

/** Runs of inline tokens become one paragraph each; blocks stay as they are. */
private fun groupBlocks(text: String): List<Any> =
    FeedMessageDocument.groupFeedBlocks(FeedMarkdownParser.parseBlocks(text))

@Composable
private fun InlineParagraph(
    tokens: List<FeedInline>,
    style: BodyStyle,
    scope: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = style.fontSize,
    lineHeight: TextUnit = style.lineHeight,
    fontWeight: FontWeight? = null,
    color: Color = LocalKurozoraColors.current.textPrimary,
    stickerEm: Float = STICKER_EM,
) {
    val colors = LocalKurozoraColors.current
    val stickers = remember { mutableSetOf<String>() }
    val hiddenRanges = remember { mutableListOf<IntRange>() }
    val text = remember(tokens, style.revealed, colors, style.links, scope) {
        stickers.clear()
        hiddenRanges.clear()
        buildAnnotatedString {
            appendInline(tokens, colors, InlineContext(scope, style, stickers, hiddenRanges = hiddenRanges), style.links)
        }
    }
    var textLayout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val maskColor = colors.bgTertiary
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        inlineContent = stickerContent(stickers, stickerEm),
        onTextLayout = { textLayout = it },
        modifier = modifier
            .opaqueSpoilerMask(hiddenRanges, textLayout, maskColor)
            .spoilerSemantics(tokens, style, scope),
    )
}

/**
 * Draws an opaque cover over every closed spoiler range after text layout so colored emojis,
 * underlines, strikethroughs and code backgrounds can never bleed through `Color.Transparent`.
 */
private fun Modifier.opaqueSpoilerMask(
    hiddenRanges: List<IntRange>,
    layout: TextLayoutResult?,
    maskColor: Color,
): Modifier {
    if (hiddenRanges.isEmpty() || layout == null) return this
    return drawWithContent {
        drawContent()
        val maxLen = layout.layoutInput.text.length
        hiddenRanges.forEach { range ->
            val start = range.first.coerceIn(0, maxLen)
            val end = range.last.coerceIn(0, maxLen)
            if (start < end) {
                drawPath(layout.getPathForRange(start, end), color = maskColor)
            }
        }
    }
}

/**
 * What [appendInline] needs to draw and open spoilers and to collect stickers. [hidden] is true
 * inside a closed spoiler, where nothing may show: not a link's color, a code box or a sticker.
 */
private class InlineContext(
    val scope: String,
    val style: BodyStyle,
    val stickers: MutableSet<String>,
    val hidden: Boolean = false,
    val hiddenRanges: MutableList<IntRange>? = null,
) {
    fun hiding() = InlineContext(scope, style, stickers, hidden = true, hiddenRanges = null)
}

/**
 * Hidden spoiler words are only drawn transparent, so TalkBack would read them aloud. While any
 * spoiler in [tokens] is closed, TalkBack hears "[Spoiler]" in its place instead, and a double
 * tap opens the closed ones. A finger opens each spoiler on its own, by tapping it.
 */
@Composable
private fun Modifier.spoilerSemantics(tokens: List<FeedInline>, style: BodyStyle, scope: String): Modifier {
    val closed = remember(tokens, scope, style.revealed) {
        buildList { tokens.forEach { it.collectSpoilers(scope, this) } }.filterNot { it in style.revealed }
    }
    if (closed.isEmpty()) return this
    val mask = "[" + stringResource(R.string.feed_spoiler) + "]"
    val label = stringResource(R.string.feed_tap_to_reveal)
    val spoken = remember(tokens, mask, closed) { buildString { tokens.forEach { appendSpoken(it, scope, closed, mask) } } }
    return clearAndSetSemantics {
        contentDescription = spoken
        onClick(label) { style.onReveal(closed); true }
    }
}

private fun FeedInline.collectSpoilers(scope: String, into: MutableList<String>) {
    when (this) {
        is FeedInline.Styled -> {
            if (style == FeedInlineStyle.Spoiler) into += spoilerKey(scope, this)
            children.forEach { it.collectSpoilers(scope, into) }
        }
        is FeedInline.Link -> label.forEach { it.collectSpoilers(scope, into) }
        else -> Unit
    }
}

/** The text TalkBack reads: closed spoilers become [mask], everything else reads as written. */
private fun StringBuilder.appendSpoken(token: FeedInline, scope: String, closed: List<String>, mask: String) {
    when {
        token is FeedInline.Styled && token.style == FeedInlineStyle.Spoiler && spoilerKey(scope, token) in closed -> append(mask)
        token is FeedInline.Styled -> token.children.forEach { appendSpoken(it, scope, closed, mask) }
        token is FeedInline.Link -> token.label.forEach { appendSpoken(it, scope, closed, mask) }
        else -> append(FeedMarkdownPlainText.ofInline(listOf(token)))
    }
}

@Composable
private fun ListBody(block: FeedBlock.ListBlock, style: BodyStyle, scope: String) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        block.items.forEachIndexed { index, item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    item.checked != null -> Icon(
                        imageVector = if (item.checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                        contentDescription = stringResource(if (item.checked) R.string.feed_task_done else R.string.feed_task_open),
                        tint = if (item.checked) colors.tint else colors.textSecondary,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp),
                    )
                    else -> Text(
                        text = if (block.isOrdered) "${block.startNumber + index}." else "•",
                        color = colors.textSecondary,
                        fontSize = style.fontSize,
                        lineHeight = style.lineHeight,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 16.dp),
                    )
                }
                InlineParagraph(item.content, style, "$scope/$index")
            }
        }
    }
}

@Composable
private fun TableBody(block: FeedBlock.Table, style: BodyStyle, scope: String) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, colors.borderPrimary, shape),
    ) {
        (listOf(block.header) + block.rows).forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(if (rowIndex == 0) colors.bgSecondary else Color.Transparent),
            ) {
                block.header.indices.forEach { column ->
                    val cell = row.getOrNull(column).orEmpty()
                    val align = when (block.alignments.getOrNull(column)) {
                        FeedTableAlignment.Center -> TextAlign.Center
                        FeedTableAlignment.Right -> TextAlign.End
                        else -> TextAlign.Start
                    }
                    val cellScope = "$scope/$rowIndex/$column"
                    val stickers = remember { mutableSetOf<String>() }
                    val hiddenRanges = remember { mutableListOf<IntRange>() }
                    val cellText = remember(cell, style.revealed, colors, style.links, cellScope, rowIndex) {
                        stickers.clear()
                        hiddenRanges.clear()
                        buildAnnotatedString {
                            val context = InlineContext(cellScope, style, stickers, hiddenRanges = hiddenRanges)
                            if (rowIndex == 0) {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    appendInline(cell, colors, context, style.links)
                                }
                            } else {
                                appendInline(cell, colors, context, style.links)
                            }
                        }
                    }
                    var cellLayout by remember(cellText) { mutableStateOf<TextLayoutResult?>(null) }
                    Text(
                        text = cellText,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        textAlign = align,
                        inlineContent = stickerContent(stickers),
                        onTextLayout = { cellLayout = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .opaqueSpoilerMask(hiddenRanges, cellLayout, colors.bgTertiary)
                            .spoilerSemantics(cell, style, cellScope)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** How tall a sticker is in running text, in the text's own size. */
private const val STICKER_EM = 2.2f

private fun stickerOf(name: String) =
    if (name.startsWith(STICKER_PREFIX)) KuroChanStickerCatalog.stickers.firstOrNull { it.id == name.removePrefix(STICKER_PREFIX) } else null

/** True when `:[name]:` draws as a picture or an emoji rather than staying text. */
private fun isGlyph(name: String): Boolean = stickerOf(name) != null || UnicodeEmojiCatalog.byCode(name) != null

private fun stickerContent(names: Set<String>, em: Float = STICKER_EM): Map<String, InlineTextContent> = names.associateWith { name ->
    val sticker = stickerOf(name)
    InlineTextContent(Placeholder(em.em, em.em, PlaceholderVerticalAlign.TextCenter)) {
        AsyncImage(
            model = sticker?.let { "file:///android_asset/${KuroChanStickerCatalog.assetPathFor(it.fileName)}" },
            contentDescription = sticker?.accessibilityText,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private val inlineStyles = mapOf(
    FeedInlineStyle.Bold to EditorStyle.Bold,
    FeedInlineStyle.Italic to EditorStyle.Italic,
    FeedInlineStyle.Underline to EditorStyle.Underline,
    FeedInlineStyle.Strikethrough to EditorStyle.Strikethrough,
    FeedInlineStyle.Highlight to EditorStyle.Highlight,
    FeedInlineStyle.Superscript to EditorStyle.Superscript,
    FeedInlineStyle.Subscript to EditorStyle.Subscript,
)

/**
 * Only web addresses open; anything else in a link, such as `javascript:`, stays text. The
 * scheme comes back in lower case, since a keyboard may have written "Https://".
 */
internal fun webAddress(raw: String): String? {
    val trimmed = raw.trim()
    val scheme = listOf("https://", "http://").firstOrNull { trimmed.startsWith(it, ignoreCase = true) } ?: return null
    return scheme + trimmed.substring(scheme.length)
}

/**
 * Appends [tokens] without their markers. Kuro-chan stickers become inline content named in the
 * context's stickers. A closed spoiler is a tap target of its own, and nothing inside it opens
 * until it is revealed, so a tap meant to reveal it never follows a hidden link.
 */
private fun AnnotatedString.Builder.appendInline(
    tokens: List<FeedInline>,
    colors: KurozoraColorTokens,
    context: InlineContext,
    links: FeedMarkdownLinks?,
) {
    val stickers = context.stickers
    val linkStyle = TextLinkStyles(SpanStyle(color = colors.tint, textDecoration = TextDecoration.Underline))
    val mentionStyle = SpanStyle(color = colors.tint, fontWeight = FontWeight.SemiBold)
    fun link(target: String?, onOpen: ((String) -> Unit)?, styles: TextLinkStyles, content: AnnotatedString.Builder.() -> Unit) {
        if (target != null && onOpen != null) {
            withLink(LinkAnnotation.Clickable(tag = "feed_link", styles = styles, linkInteractionListener = { onOpen(target) })) { content() }
        } else {
            withStyle(styles.style ?: SpanStyle()) { content() }
        }
    }
    tokens.forEach { token ->
        when (token) {
            is FeedInline.Text -> append(token.content)
            is FeedInline.Styled -> if (token.style == FeedInlineStyle.Spoiler && context.hidden) {
                // A spoiler inside a closed one opens with it.
                appendInline(token.children, colors, context, links = null)
            } else if (token.style == FeedInlineStyle.Spoiler) {
                val key = spoilerKey(context.scope, token)
                if (key in context.style.revealed) {
                    withStyle(SpanStyle(background = colors.textPrimary.copy(alpha = 0.1f))) {
                        appendInline(token.children, colors, context, links)
                    }
                } else {
                    val hidden = SpanStyle(color = Color.Transparent, background = colors.bgTertiary)
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "feed_spoiler",
                            styles = TextLinkStyles(hidden),
                            linkInteractionListener = { context.style.onReveal(listOf(key)) },
                        )
                    ) {
                        val start = length
                        appendInline(token.children, colors, context.hiding(), links = null)
                        val end = length
                        // Added last, so it wins over every color and background the words inside set.
                        addStyle(hidden, start, end)
                        if (end > start) context.hiddenRanges?.add(start..end)
                    }
                }
            } else {
                withStyle(editorSpanStyle(inlineStyles.getValue(token.style), colors)) {
                    appendInline(token.children, colors, context, links)
                }
            }
            is FeedInline.Code -> withStyle(editorSpanStyle(EditorStyle.Code, colors)) {
                token.children.forEach { if (it is FeedInline.Text) append(it.content) }
            }
            is FeedInline.Emoji -> {
                val emoji = UnicodeEmojiCatalog.byCode(token.name)
                when {
                    stickerOf(token.name) != null && !context.hidden -> {
                        stickers += token.name
                        appendInlineContent(token.name, ":${token.name}:")
                    }
                    // `:smile:` is 😄, as kurozora.app shows it.
                    emoji != null -> append(emoji.character)
                    else -> withStyle(SpanStyle(color = colors.tint)) { append(":${token.name}:") }
                }
            }
            is FeedInline.CandidateMention -> link(catalogQuery(token), links?.onOpenTag, TextLinkStyles(mentionStyle)) {
                append(token.content)
            }
            is FeedInline.Link -> link(webAddress(token.rawHref), links?.onOpenUrl, linkStyle) {
                appendInline(token.label, colors, context, links)
            }
            is FeedInline.Url -> link(webAddress(token.url), links?.onOpenUrl, TextLinkStyles(SpanStyle(color = colors.tint))) {
                append(token.url.removePrefix(token.scheme))
            }
            is FeedInline.Mention -> link(token.username, links?.onOpenMention, TextLinkStyles(mentionStyle)) {
                append("@${token.username}")
            }
            is FeedInline.Hashtag -> link(token.tag, links?.onOpenHashtag, TextLinkStyles(mentionStyle)) {
                append("#${token.tag}")
            }
        }
    }
}

/** A catalog tag as search words: `[[sousou-no-frieren]]` holds a slug, so its dashes are spaces. */
private fun catalogQuery(tag: FeedInline.CandidateMention): String =
    if (tag.opener == "[[") tag.content.replace('-', ' ').trim() else tag.content.trim()

/** The kurozora.app page of an `@handle`, for when the app's router is not available. */
internal object FeedMentionWebUrl {
    fun of(handle: String): String = "https://kurozora.app/profile/" + handle.trim().removePrefix("@")
}
