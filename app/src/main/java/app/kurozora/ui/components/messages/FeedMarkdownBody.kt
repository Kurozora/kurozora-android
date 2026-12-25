package app.kurozora.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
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
import app.kurozora.core.feed.markdown.FeedInline
import app.kurozora.core.feed.markdown.FeedInlineStyle
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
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

/** Where taps on a message's links and `@mentions` go; null leaves them as styled text. */
class FeedMarkdownLinks(
    val onOpenUrl: (String) -> Unit,
    val onOpenMention: (String) -> Unit,
)

/**
 * A feed message as kurozora.app draws it: formatting applied, markers gone, Kuro-chan stickers
 * as pictures, spoilers hidden until tapped, lists, tables and code. The composer's preview and
 * the feed both use it, so a post looks the same before and after it is sent.
 *
 * Other `:token:` glyphs, whose pictures live on the server, keep their name, and catalog tags
 * stay tinted text: the API does not say which item a tag points to.
 */
@Composable
fun FeedMarkdownBody(
    text: String,
    revealSpoilers: Boolean,
    onToggleSpoilers: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
    lineHeight: TextUnit = 24.sp,
    links: FeedMarkdownLinks? = null,
) {
    val colors = LocalKurozoraColors.current
    val blocks = remember(text) { groupBlocks(text) }
    val style = BodyStyle(fontSize, lineHeight, revealSpoilers, onToggleSpoilers, links)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            @Suppress("UNCHECKED_CAST")
            when (block) {
                is List<*> -> InlineParagraph(block as List<FeedInline>, style)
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
                is FeedBlock.ListBlock -> ListBody(block, style)
                is FeedBlock.Table -> TableBody(block, style)
                is FeedBlock.Gallery -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.urls.forEach { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgSecondary),
                        )
                    }
                }
            }
        }
    }
}

private class BodyStyle(
    val fontSize: TextUnit,
    val lineHeight: TextUnit,
    val revealSpoilers: Boolean,
    val onToggleSpoilers: () -> Unit,
    val links: FeedMarkdownLinks?,
)

/** Runs of inline tokens become one paragraph each; blocks stay as they are. */
private fun groupBlocks(text: String): List<Any> {
    val grouped = mutableListOf<Any>()
    var paragraph = mutableListOf<FeedInline>()
    FeedMarkdownParser.parseBlocks(text).forEach { token ->
        if (token is FeedInline) {
            paragraph.add(token)
        } else {
            if (paragraph.isNotEmpty()) grouped.add(paragraph)
            paragraph = mutableListOf()
            grouped.add(token)
        }
    }
    if (paragraph.isNotEmpty()) grouped.add(paragraph)
    return grouped
}

@Composable
private fun InlineParagraph(tokens: List<FeedInline>, style: BodyStyle) {
    val colors = LocalKurozoraColors.current
    val stickers = remember { mutableSetOf<String>() }
    val text = remember(tokens, style.revealSpoilers, colors, style.links) {
        stickers.clear()
        buildAnnotatedString { appendInline(tokens, colors, style.revealSpoilers, stickers, style.links) }
    }
    Text(
        text = text,
        color = colors.textPrimary,
        fontSize = style.fontSize,
        lineHeight = style.lineHeight,
        inlineContent = stickerContent(stickers),
        modifier = Modifier.spoilerToggle(tokens, style),
    )
}

/**
 * Taps on text with a spoiler show or hide it. While hidden, TalkBack hears "[Spoiler]" in its
 * place: the hidden words are only drawn transparent, so a screen reader would read them aloud.
 */
@Composable
private fun Modifier.spoilerToggle(tokens: List<FeedInline>, style: BodyStyle): Modifier {
    val hasSpoiler = remember(tokens) { tokens.any { it.containsSpoiler() } }
    if (!hasSpoiler) return this
    val mask = "[" + stringResource(R.string.feed_spoiler) + "]"
    val label = stringResource(if (style.revealSpoilers) R.string.feed_hide else R.string.feed_tap_to_reveal)
    val toggle = clickable(onClickLabel = label, onClick = style.onToggleSpoilers)
    if (style.revealSpoilers) return toggle
    val spoken = remember(tokens, mask) { FeedMarkdownPlainText.ofInline(tokens, mask) }
    return toggle.clearAndSetSemantics {
        contentDescription = spoken
        onClick(label) { style.onToggleSpoilers(); true }
    }
}

@Composable
private fun ListBody(block: FeedBlock.ListBlock, style: BodyStyle) {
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
                InlineParagraph(item.content, style)
            }
        }
    }
}

@Composable
private fun TableBody(block: FeedBlock.Table, style: BodyStyle) {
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
                    val stickers = remember { mutableSetOf<String>() }
                    Text(
                        text = buildAnnotatedString {
                            if (rowIndex == 0) {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    appendInline(cell, colors, style.revealSpoilers, stickers, style.links)
                                }
                            } else {
                                appendInline(cell, colors, style.revealSpoilers, stickers, style.links)
                            }
                        },
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        textAlign = align,
                        inlineContent = stickerContent(stickers),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .spoilerToggle(cell, style)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

private fun stickerContent(names: Set<String>): Map<String, InlineTextContent> = names.associateWith { name ->
    val sticker = KuroChanStickerCatalog.stickers.firstOrNull { it.id == name.removePrefix(STICKER_PREFIX) }
    InlineTextContent(Placeholder(2.2.em, 2.2.em, PlaceholderVerticalAlign.TextCenter)) {
        AsyncImage(
            model = sticker?.let { "file:///android_asset/${KuroChanStickerCatalog.assetPathFor(it.fileName)}" },
            contentDescription = sticker?.accessibilityText,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun FeedInline.containsSpoiler(): Boolean = when (this) {
    is FeedInline.Styled -> style == FeedInlineStyle.Spoiler || children.any { it.containsSpoiler() }
    is FeedInline.Link -> label.any { it.containsSpoiler() }
    else -> false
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

/** Only web addresses open; anything else in a link, such as `javascript:`, stays text. */
private fun webAddress(raw: String): String? {
    val trimmed = raw.trim()
    return trimmed.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
}

/** Appends [tokens] without their markers; Kuro-chan stickers become inline content named in [stickers]. */
private fun AnnotatedString.Builder.appendInline(
    tokens: List<FeedInline>,
    colors: KurozoraColorTokens,
    revealSpoilers: Boolean,
    stickers: MutableSet<String>,
    links: FeedMarkdownLinks?,
) {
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
            is FeedInline.Styled -> {
                val style = if (token.style == FeedInlineStyle.Spoiler) {
                    if (revealSpoilers) {
                        SpanStyle(background = colors.textPrimary.copy(alpha = 0.1f))
                    } else {
                        SpanStyle(color = Color.Transparent, background = colors.textSecondary)
                    }
                } else {
                    editorSpanStyle(inlineStyles.getValue(token.style), colors)
                }
                withStyle(style) { appendInline(token.children, colors, revealSpoilers, stickers, links) }
            }
            is FeedInline.Code -> withStyle(editorSpanStyle(EditorStyle.Code, colors)) {
                token.children.forEach { if (it is FeedInline.Text) append(it.content) }
            }
            is FeedInline.Emoji -> {
                val isSticker = token.name.startsWith(STICKER_PREFIX) &&
                    KuroChanStickerCatalog.stickers.any { it.id == token.name.removePrefix(STICKER_PREFIX) }
                if (isSticker) {
                    stickers += token.name
                    appendInlineContent(token.name, ":${token.name}:")
                } else {
                    withStyle(SpanStyle(color = colors.tint)) { append(":${token.name}:") }
                }
            }
            is FeedInline.CandidateMention -> withStyle(mentionStyle) { append(token.content) }
            is FeedInline.Link -> link(webAddress(token.rawHref), links?.onOpenUrl, linkStyle) {
                appendInline(token.label, colors, revealSpoilers, stickers, links)
            }
            is FeedInline.Url -> link(webAddress(token.url), links?.onOpenUrl, TextLinkStyles(SpanStyle(color = colors.tint))) {
                append(token.url.removePrefix(token.scheme))
            }
            is FeedInline.Mention -> link(token.username, links?.onOpenMention, TextLinkStyles(mentionStyle)) {
                append("@${token.username}")
            }
            is FeedInline.Hashtag -> withStyle(mentionStyle) { append("#${token.tag}") }
        }
    }
}

/** The kurozora.app page of an `@handle`, for when the app's router is not available. */
internal object FeedMentionWebUrl {
    fun of(handle: String): String = "https://kurozora.app/profile/" + handle.trim().removePrefix("@")
}
