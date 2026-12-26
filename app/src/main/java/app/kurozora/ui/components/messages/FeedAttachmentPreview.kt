package app.kurozora.ui.components.messages

import androidx.compose.ui.res.stringResource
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
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import app.kurozora.ui.screens.feed.compose.expression.FavoriteStar
import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.feed.gifs.FavoriteGifStore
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
import app.kurozora.ui.R
import app.kurozora.ui.components.InlineTranslateActionRow
import app.kurozora.ui.components.media.KurozoraMediaLightbox
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.ui.components.media.MediaLightboxState
import app.kurozora.ui.components.rememberInlineTranslation
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.ui.components.InlineTranslationPhase
import app.kurozora.core.feed.markdown.FeedBodyTypography
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.feed.markdown.FeedMessageDocument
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
    messageKey: Any = bodyText,
    isSelectable: Boolean = false,
    fontSize: androidx.compose.ui.unit.TextUnit = FeedBodyTypography.fontSize,
    lineHeight: androidx.compose.ui.unit.TextUnit = FeedBodyTypography.lineHeight,
) {
    val colors = LocalKurozoraColors.current
    // Single-pass parse shared across markdown rendering, gallery grouping, link cards and translation.
    val doc = remember(bodyText) { FeedMessageDocument.parse(bodyText) }
    val translation = rememberInlineTranslation(originalText = doc.plainText)
    val resolver = remember {
        runCatching { GlobalContext.getOrNull()?.get<FeedLinkPreviewResolver>() }.getOrNull()
    }
    var lightboxState by remember { mutableStateOf<MediaLightboxState?>(null) }
    val deepLinkBus = remember { runCatching { GlobalContext.getOrNull()?.get<DeepLinkBus>() }.getOrNull() }
    val markdownLinks = remember(onOpenLink, deepLinkBus) {
        FeedMarkdownLinks(
            onOpenUrl = onOpenLink,
            // Profiles open in the app, by the user's id; without the app's router, the web page.
            onOpenMention = { handle ->
                if (deepLinkBus != null) deepLinkBus.emitUserHandle(handle) else onOpenLink(FeedMentionWebUrl.of(handle))
            },
            // The API has no hashtag feed, and a catalog tag does not say what kind of item it
            // names, so both open the app's search; without the router they stay text.
            onOpenHashtag = deepLinkBus?.let { bus -> { tag -> bus.emitSearch(tag) } },
            onOpenTag = deepLinkBus?.let { bus -> { words -> bus.emitSearch(words) } },
            onOpenImages = { urls, index ->
                lightboxState = MediaLightboxState(urls.map { MediaLightboxItem(url = it) }, initialIndex = index)
            },
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (doc.displayText.isNotBlank()) {
            val translated = (translation.phase as? InlineTranslationPhase.Translated)?.text
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (translated != null) {
                    Text(text = translated, color = colors.textPrimary, fontSize = fontSize, lineHeight = lineHeight)
                } else {
                    FeedMarkdownBody(
                        blocks = doc.blocks,
                        stateKey = "$messageKey:${doc.displayText}",
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        links = markdownLinks,
                        isSelectable = isSelectable,
                    )
                }
                InlineTranslateActionRow(
                    controller = translation,
                    translateLabelRes = if (isReply) R.string.translate_reply else R.string.translate_post,
                )
            }
        }

        if (doc.galleryUrls.isNotEmpty()) {
            FeedMediaGrid(
                items = doc.galleryUrls.map { url ->
                    FeedMediaItem(model = url, description = if (isAnimatedMediaUrl(url)) "GIF" else null)
                },
                onOpen = { index ->
                    lightboxState = MediaLightboxState(
                        items = doc.galleryUrls.map { MediaLightboxItem(url = it, title = if (isAnimatedMediaUrl(it)) "GIF" else null) },
                        initialIndex = index,
                    )
                },
            )
        }

        val allSingleImages = remember(doc.singleMediaUrls) { doc.singleMediaUrls.filter { isDirectImageUrl(it) } }
        doc.cardAttachmentUrls.forEach { url ->
            key(url) {
                FeedAttachmentPreviewItem(
                    url = url,
                    resolver = resolver,
                    onOpenLink = onOpenLink,
                    onOpenLightbox = { media ->
                        val items = if (allSingleImages.size > 1 && media.mediaUrl in allSingleImages) {
                            allSingleImages.map { MediaLightboxItem(url = it, title = if (isAnimatedMediaUrl(it)) "GIF" else null) }
                        } else {
                            listOf(MediaLightboxItem(url = media.mediaUrl, title = media.badgeLabel))
                        }
                        val initial = items.indexOfFirst { it.url == media.mediaUrl }.coerceAtLeast(0)
                        lightboxState = MediaLightboxState(items = items, initialIndex = initial)
                    },
                )
            }
        }
    }

    lightboxState?.let { gallery ->
        KurozoraMediaLightbox(state = gallery, onDismiss = { lightboxState = null })
    }
}

/**
 * The cards the feed will show under a post for [urls]: link previews, videos, GIFs and
 * pictures, as [FeedRichMessageContent] draws them. Taps do nothing, since the composer shows
 * them only to say what the post will look like.
 */
@Composable
fun FeedAttachmentCards(urls: List<String>, modifier: Modifier = Modifier) {
    if (urls.isEmpty()) return
    val resolver = remember {
        runCatching { GlobalContext.getOrNull()?.get<FeedLinkPreviewResolver>() }.getOrNull()
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        urls.forEach { url ->
            key(url) {
                FeedAttachmentPreviewItem(url = url, resolver = resolver, onOpenLink = {}, onOpenLightbox = {}, favoriteGifs = null)
            }
        }
    }
}

@Composable
private fun FeedAttachmentPreviewItem(
    url: String,
    resolver: FeedLinkPreviewResolver?,
    onOpenLink: (String) -> Unit,
    onOpenLightbox: (LightboxMedia) -> Unit,
    favoriteGifs: FavoriteGifStore? = remember {
        runCatching { GlobalContext.getOrNull()?.get<FavoriteGifStore>() }.getOrNull()
    },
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
                        favorite = if (attachment.isGif) favoriteGifs?.let { FeedGif(attachment.url, attachment.url) to it } else null,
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
                        // The share page goes into a post, so the GIF keeps its source.
                        favorite = favoriteGifs?.let { FeedGif(attachment.sourceUrl, attachment.gifUrl) to it },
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
    /** A GIF and where it is starred: the card then carries Discord's star. */
    favorite: Pair<FeedGif, FavoriteGifStore>? = null,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(12.dp)
    var loadFailed by remember(mediaUrl) { mutableStateOf(false) }
    val favoriteVersion = favorite?.second?.version?.collectAsState()?.value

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
                    contentDescription = stringResource(R.string.feed_media_unavailable),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.feed_open_media_in_browser),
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
                contentDescription = badgeLabel ?: stringResource(R.string.feed_attached_media),
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                onSuccess = { loadFailed = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f),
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
            favorite?.let { (gif, store) ->
                val isFavorite = remember(favoriteVersion, gif.url) { store.isFavorite(gif.url) }
                FavoriteStar(
                    isFavorite = isFavorite,
                    onToggle = { store.toggle(gif) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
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
                    text = embed.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.feed_watch_on_youtube),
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
                            contentDescription = embed.title ?: stringResource(R.string.feed_youtube_thumbnail),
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
                            contentDescription = stringResource(R.string.feed_play_on_youtube),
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
