package app.kurozora.ui.screens.feed.compose.components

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.markdown.EditorStyle
import app.kurozora.core.feed.markdown.FeedBlock
import app.kurozora.core.feed.markdown.FeedInline
import app.kurozora.core.feed.markdown.FeedInlineStyle
import app.kurozora.core.feed.markdown.FeedMarkdownParser
import app.kurozora.core.feed.markdown.FeedTableAlignment
import app.kurozora.core.stickers.KuroChanStickerCatalog
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

private const val STICKER_PREFIX = "kurochan-"

/**
 * The post as the feed will show it: formatting applied, markers gone, Kuro-chan stickers as
 * pictures and spoilers hidden until tapped. Other `:token:` glyphs, whose pictures live on the
 * server, keep their name.
 */
@Composable
internal fun FeedMarkdownPreview(text: String, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    var revealSpoilers by rememberSaveable { mutableStateOf(false) }
    // Runs of inline tokens become one paragraph each; blocks stay as they are.
    val blocks = remember(text) {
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
        grouped
    }

    if (text.isBlank()) {
        Text(
            text = stringResource(R.string.feed_composer_preview_empty),
            color = colors.textSecondary,
            fontSize = 15.sp,
            modifier = modifier.padding(top = 8.dp),
        )
        return
    }

    Column(modifier = modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            @Suppress("UNCHECKED_CAST")
            when (block) {
                is List<*> -> InlineParagraph(
                    tokens = (block as List<FeedInline>),
                    revealSpoilers = revealSpoilers,
                    onToggleSpoilers = { revealSpoilers = !revealSpoilers },
                )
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
                is FeedBlock.ListBlock -> ListPreview(block, revealSpoilers) { revealSpoilers = !revealSpoilers }
                is FeedBlock.Table -> TablePreview(block, revealSpoilers)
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

@Composable
private fun InlineParagraph(
    tokens: List<FeedInline>,
    revealSpoilers: Boolean,
    onToggleSpoilers: () -> Unit,
    fontSize: Int = 17,
) {
    val colors = LocalKurozoraColors.current
    val stickers = remember { mutableSetOf<String>() }
    val text = remember(tokens, revealSpoilers, colors) {
        stickers.clear()
        buildAnnotatedString { appendInline(tokens, colors, revealSpoilers, stickers) }
    }
    val hasSpoiler = remember(tokens) { tokens.any { it.containsSpoiler() } }
    Text(
        text = text,
        color = colors.textPrimary,
        fontSize = fontSize.sp,
        lineHeight = (fontSize + 7).sp,
        inlineContent = stickerContent(stickers),
        modifier = if (hasSpoiler) Modifier.clickable(onClick = onToggleSpoilers) else Modifier,
    )
}

@Composable
private fun ListPreview(block: FeedBlock.ListBlock, revealSpoilers: Boolean, onToggleSpoilers: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        block.items.forEachIndexed { index, item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    item.checked != null -> Icon(
                        imageVector = if (item.checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (item.checked) colors.tint else colors.textSecondary,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp),
                    )
                    else -> Text(
                        text = if (block.isOrdered) "${block.startNumber + index}." else "•",
                        color = colors.textSecondary,
                        fontSize = 17.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 16.dp),
                    )
                }
                InlineParagraph(item.content, revealSpoilers, onToggleSpoilers)
            }
        }
    }
}

@Composable
private fun TablePreview(block: FeedBlock.Table, revealSpoilers: Boolean) {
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
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendInline(cell, colors, revealSpoilers, stickers) }
                            } else {
                                appendInline(cell, colors, revealSpoilers, stickers)
                            }
                        },
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        textAlign = align,
                        inlineContent = stickerContent(stickers),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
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

/** Appends [tokens] without their markers; Kuro-chan stickers become inline content named in [stickers]. */
private fun AnnotatedString.Builder.appendInline(
    tokens: List<FeedInline>,
    colors: KurozoraColorTokens,
    revealSpoilers: Boolean,
    stickers: MutableSet<String>,
) {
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
                withStyle(style) { appendInline(token.children, colors, revealSpoilers, stickers) }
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
            is FeedInline.CandidateMention -> withStyle(SpanStyle(color = colors.tint, fontWeight = FontWeight.SemiBold)) {
                append(token.content)
            }
            is FeedInline.Link -> withStyle(SpanStyle(color = colors.tint, textDecoration = TextDecoration.Underline)) {
                appendInline(token.label, colors, revealSpoilers, stickers)
            }
            is FeedInline.Url -> withStyle(SpanStyle(color = colors.tint)) {
                append(token.url.removePrefix(token.scheme))
            }
            is FeedInline.Mention -> withStyle(SpanStyle(color = colors.tint, fontWeight = FontWeight.SemiBold)) {
                append("@${token.username}")
            }
            is FeedInline.Hashtag -> withStyle(SpanStyle(color = colors.tint, fontWeight = FontWeight.SemiBold)) {
                append("#${token.tag}")
            }
        }
    }
}
