package app.kurozora.ui.components.messages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.ui.R
import app.kurozora.ui.components.InlineTranslateActionRow
import app.kurozora.ui.components.rememberInlineTranslation
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import org.koin.core.context.GlobalContext

private val YOUTUBE_ACCENT_RED = Color(0xFFFF0000)

private sealed interface FeedAttachmentState {
    data object Loading : FeedAttachmentState
    data object Empty : FeedAttachmentState
    data class Resolved(val attachment: FeedAttachment) : FeedAttachmentState
}

private data class LightboxMedia(
    val mediaUrl: String,
    val sourceUrl: String,
    val badgeLabel: String?,
)

/**
 * Parses `#RGB`, `#RRGGBB`, or `#AARRGGBB` hex colors into a Compose [Color], returning `null` on invalid input.
 */
internal fun parseHexColorOrNull(hex: String?): Color? {
    val cleaned = hex?.trim()?.removePrefix("#")?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching {
        when (cleaned.length) {
            3 -> {
                val expanded = buildString(6) {
                    cleaned.forEach { ch -> append(ch).append(ch) }
                }
                Color(0xFF000000L or expanded.toLong(16))
            }
            6 -> Color(0xFF000000L or cleaned.toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> null
        }
    }.getOrNull()
}

/**
 * Renders rich Discord-style feed message content:
 * - Clickable highlighted links inline inside [bodyText]
 * - Animated GIFs / WebPs & images with frosted GIF badges and fullscreen lightbox viewer
 * - Discord-style left-accent-stripe YouTube video cards and OpenGraph / Twitter Card website embeds
 */
@Composable
fun FeedRichMessageContent(
    bodyText: String,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    isReply: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val parsed = remember(bodyText) { parseFeedMessageContent(bodyText) }
    val translation = rememberInlineTranslation(originalText = parsed.displayText)
    val resolver = remember {
        runCatching { GlobalContext.getOrNull()?.get<FeedLinkPreviewResolver>() }.getOrNull()
    }
    var lightboxMedia by remember { mutableStateOf<LightboxMedia?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (parsed.displayText.isNotBlank()) {
            val displayedProse = translation.displayedText
            val displayedLinks = remember(displayedProse, parsed) {
                if (displayedProse == parsed.displayText) {
                    parsed.links
                } else {
                    parseFeedMessageContent(displayedProse).links
                }
            }
            val annotatedText = remember(displayedProse, displayedLinks, colors.tint) {
                buildAnnotatedString {
                    append(displayedProse)
                    displayedLinks.forEach { span ->
                        if (span.start in 0..displayedProse.length &&
                            span.end in span.start..displayedProse.length
                        ) {
                            addLink(
                                clickable = LinkAnnotation.Clickable(
                                    tag = "feed_url",
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = colors.tint,
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                    ),
                                    linkInteractionListener = { onOpenLink(span.url) },
                                ),
                                start = span.start,
                                end = span.end,
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = annotatedText,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                InlineTranslateActionRow(
                    controller = translation,
                    translateLabelRes = if (isReply) R.string.translate_reply else R.string.translate_post,
                )
            }
        }

        parsed.attachmentUrls.forEach { url ->
            FeedAttachmentPreviewItem(
                url = url,
                resolver = resolver,
                onOpenLink = onOpenLink,
                onOpenLightbox = { media -> lightboxMedia = media },
            )
        }
    }

    lightboxMedia?.let { media ->
        FeedMediaLightboxDialog(
            media = media,
            onDismiss = { lightboxMedia = null },
            onOpenInBrowser = {
                lightboxMedia = null
                onOpenLink(media.sourceUrl)
            },
        )
    }
}

@Composable
private fun FeedAttachmentPreviewItem(
    url: String,
    resolver: FeedLinkPreviewResolver?,
    onOpenLink: (String) -> Unit,
    onOpenLightbox: (LightboxMedia) -> Unit,
) {
    val initialState = remember(url) {
        if (isDirectImageUrl(url)) {
            FeedAttachmentState.Resolved(
                FeedAttachment.Image(url = url, isGif = isAnimatedMediaUrl(url))
            )
        } else {
            FeedAttachmentState.Loading
        }
    }

    val attachmentState by produceState<FeedAttachmentState>(
        initialValue = initialState,
        key1 = url,
        key2 = resolver,
    ) {
        if (value is FeedAttachmentState.Resolved) return@produceState
        val resolved = resolver?.resolve(url)
        value = if (resolved != null) {
            FeedAttachmentState.Resolved(resolved)
        } else {
            FeedAttachmentState.Empty
        }
    }

    when (val state = attachmentState) {
        is FeedAttachmentState.Resolved -> {
            when (val attachment = state.attachment) {
                is FeedAttachment.Image -> {
                    val badge = if (attachment.isGif) "GIF" else null
                    FeedMediaAttachmentCard(
                        mediaUrl = attachment.url,
                        badgeLabel = badge,
                        onClick = {
                            onOpenLightbox(
                                LightboxMedia(
                                    mediaUrl = attachment.url,
                                    sourceUrl = attachment.url,
                                    badgeLabel = badge,
                                )
                            )
                        },
                        onFallbackOpenLink = { onOpenLink(attachment.url) },
                    )
                }

                is FeedAttachment.Gif -> {
                    val badge = "${attachment.providerName.uppercase()} · GIF"
                    FeedMediaAttachmentCard(
                        mediaUrl = attachment.gifUrl,
                        badgeLabel = badge,
                        onClick = {
                            onOpenLightbox(
                                LightboxMedia(
                                    mediaUrl = attachment.gifUrl,
                                    sourceUrl = attachment.sourceUrl,
                                    badgeLabel = badge,
                                )
                            )
                        },
                        onFallbackOpenLink = { onOpenLink(attachment.sourceUrl) },
                    )
                }

                is FeedAttachment.YouTubeEmbed -> {
                    FeedYouTubeEmbedCard(
                        embed = attachment,
                        onOpenLink = onOpenLink,
                    )
                }

                is FeedAttachment.WebEmbed -> {
                    FeedWebEmbedCard(
                        embed = attachment,
                        onOpenLink = onOpenLink,
                    )
                }
            }
        }

        FeedAttachmentState.Loading,
        FeedAttachmentState.Empty -> Unit
    }
}

@Composable
private fun FeedMediaAttachmentCard(
    mediaUrl: String,
    badgeLabel: String?,
    onClick: () -> Unit,
    onFallbackOpenLink: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(12.dp)
    var loadFailed by remember(mediaUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSecondary.copy(alpha = 0.35f))
            .border(0.5.dp, colors.borderPrimary, shape)
            .clickable {
                if (loadFailed) onFallbackOpenLink() else onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (loadFailed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.BrokenImage,
                    contentDescription = "Media unavailable",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Open media in browser ↗",
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            AsyncImage(
                model = mediaUrl,
                contentDescription = badgeLabel ?: "Attached media",
                contentScale = ContentScale.Fit,
                onError = { loadFailed = true },
                onSuccess = { loadFailed = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 300.dp),
            )
            if (!badgeLabel.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedYouTubeEmbedCard(
    embed: FeedAttachment.YouTubeEmbed,
    onOpenLink: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(8.dp)
    var thumbFailed by remember(embed.thumbnailUrl) { mutableStateOf(false) }

    Surface(
        shape = shape,
        color = colors.bgSecondary.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, colors.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onOpenLink(embed.url) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(YOUTUBE_ACCENT_RED),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = embed.siteName,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = embed.title?.takeIf { it.isNotBlank() } ?: "Watch on YouTube",
                    color = colors.tint,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!thumbFailed) {
                        AsyncImage(
                            model = embed.thumbnailUrl,
                            contentDescription = embed.title ?: "YouTube video thumbnail",
                            contentScale = ContentScale.Crop,
                            onError = { thumbFailed = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.24f)),
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play video on YouTube",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedWebEmbedCard(
    embed: FeedAttachment.WebEmbed,
    onOpenLink: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(8.dp)
    val accentColor = remember(embed.accentColorHex, colors.tint) {
        parseHexColorOrNull(embed.accentColorHex) ?: colors.tint
    }
    var imageFailed by remember(embed.imageUrl) { mutableStateOf(false) }
    val showImage = !embed.imageUrl.isNullOrBlank() && !imageFailed
    val isCompactWithThumbnail = !embed.isLargeImage && showImage

    Surface(
        shape = shape,
        color = colors.bgSecondary.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, colors.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onOpenLink(embed.url) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accentColor),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isCompactWithThumbnail) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        FeedWebEmbedTextBlock(
                            siteName = embed.siteName,
                            title = embed.title,
                            description = embed.description,
                            modifier = Modifier.weight(1f),
                        )
                        AsyncImage(
                            model = embed.imageUrl,
                            contentDescription = embed.title ?: embed.siteName,
                            contentScale = ContentScale.Crop,
                            onError = { imageFailed = true },
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgPrimary.copy(alpha = 0.5f)),
                        )
                    }
                } else {
                    FeedWebEmbedTextBlock(
                        siteName = embed.siteName,
                        title = embed.title,
                        description = embed.description,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (showImage) {
                        AsyncImage(
                            model = embed.imageUrl,
                            contentDescription = embed.title ?: embed.siteName,
                            contentScale = ContentScale.Crop,
                            onError = { imageFailed = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 210.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgPrimary.copy(alpha = 0.5f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedWebEmbedTextBlock(
    siteName: String?,
    title: String?,
    description: String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!siteName.isNullOrBlank()) {
            Text(
                text = siteName,
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                color = colors.tint,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FeedMediaLightboxDialog(
    media: LightboxMedia,
    onDismiss: () -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss,
                ),
        ) {
            AsyncImage(
                model = media.mediaUrl,
                contentDescription = media.badgeLabel ?: "Full screen media preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp, vertical = 72.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close media viewer",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                        .clickable(onClick = onOpenInBrowser)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "Open in Browser ↗",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
