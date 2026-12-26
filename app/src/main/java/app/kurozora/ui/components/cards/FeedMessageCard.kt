package app.kurozora.ui.components.cards

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shield
import kurozorakit.data.models.user.User
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.displayContent
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.util.formatRelativeOrMediumDate
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.components.messages.FeedRichMessageContent
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kurozorakit.data.models.feed.message.FeedMessage

/**
 * `FeedMessageCard` rendering directly from `kurozorakit.data.models.feed.message.FeedMessage`.
 *
 * Supports:
 * - Animated Spoiler & NSFW tap-to-reveal masking with `"Hide"` toggle once revealed
 * - Pinned & Re-shared indicators + embedded parent/quoted message with compact `20.dp` avatar
 * - Author `40.dp` avatar + role/verified micro-badges + profile navigation strictly by `user.id`
 * - Spring-animated Heart toggle, comfortable touch targets, and own/other action menus
 * - Thread/Replies sheet trigger on card body or replies icon
 */
@Composable
fun FeedMessageCard(
    message: FeedMessage,
    onAuthorClick: (String) -> Unit,
    onReplyClick: () -> Unit,
    onReshareClick: () -> Unit,
    onQuoteClick: () -> Unit,
    onHeartClick: () -> Unit,
    onShareClick: () -> Unit,
    onReportClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOwnMessage: Boolean = false,
    canModerateDelete: Boolean = false,
    onOpenThread: (() -> Unit)? = null,
    onOpenQuotedPost: ((FeedMessage) -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onPinClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    onBlockUser: ((userId: String, username: String) -> Unit)? = null,
    onIssueTimeoutClick: ((User) -> Unit)? = null,
    onModerateUserClick: ((userId: String) -> Unit)? = null,
    showDivider: Boolean = true,
    showSpoilersByDefault: Boolean = false,
    showParentEmbed: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val haptics = app.kurozora.ui.components.rememberKurozoraHaptics()
    var showReshareMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var isContentRevealed by remember(message.id) { mutableStateOf(false) }

    val attrs = message.attributes
    val author = message.relationships.users.data.firstOrNull()
    val authorAttrs = author?.attributes
    val authorId = author?.id.orEmpty()
    val authorHandle = authorAttrs?.slug?.takeIf { it.isNotBlank() } ?: "kurozora"
    val authorDisplayName = authorAttrs?.username?.takeIf { it.isNotBlank() } ?: stringResource(R.string.member_fallback_name)
    val avatarColor = parseHexColor(authorAttrs?.profile?.backgroundColor, colors.tint)
    val avatarUrl = authorAttrs?.profile.usableImageUrl()
    val isHearted = attrs.isHearted == true
    val isReShared = attrs.isReShared
    val hasSensitiveContent = attrs.isSpoiler || attrs.isNSFW
    val isMasked = (attrs.isNSFW || (attrs.isSpoiler && !showSpoilersByDefault)) && !isContentRevealed
    val bodyText = message.displayContent()
    val parentMessage = message.relationships.parent?.data?.firstOrNull()
    val timestampLabel = formatRelativeOrMediumDate(attrs.createdAtTimestamp)

    // Spring bounce animation when the user hearts a post
    var heartPopActive by remember(message.id) { mutableStateOf(false) }
    var previousHearted by remember(message.id) { mutableStateOf(isHearted) }
    LaunchedEffect(isHearted) {
        if (isHearted && !previousHearted) {
            heartPopActive = true
            delay(150L)
            heartPopActive = false
        }
        previousHearted = isHearted
    }
    val heartScale by animateFloatAsState(
        targetValue = if (heartPopActive) 1.32f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "feedHeartScale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onOpenThread != null) Modifier.clickable { onOpenThread() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (attrs.isPinned) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = stringResource(R.string.cd_pinned),
                    tint = colors.tint,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(R.string.feed_pinned_post),
                    color = colors.tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (attrs.isReShare) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Repeat,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(R.string.feed_reshared_by, isolateLtr("@$authorHandle")),
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Author Header Row + More Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = authorId.isNotBlank()) { onAuthorClick(authorId) },
            ) {
                KurozoraCircularPortrait(
                    name = authorDisplayName,
                    imageUrl = avatarUrl,
                    primaryColor = avatarColor,
                    size = 40.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = authorDisplayName,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (authorAttrs != null) {
                            UserBadgeShelf(
                                user = authorAttrs,
                                iconSize = 16.dp,
                                interactive = true,
                            )
                        }
                        if (timestampLabel.isNotEmpty()) {
                            Text(
                                text = "· $timestampLabel",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Text(
                        text = isolateLtr("@$authorHandle"),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMoreMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    modifier = Modifier
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
                ) {
                    if (isOwnMessage) {
                        if (onEditClick != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit), color = colors.textPrimary, fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = { showMoreMenu = false; onEditClick() },
                            )
                        }
                        if (onPinClick != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (attrs.isPinned) stringResource(R.string.action_unpin) else stringResource(R.string.action_pin),
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = colors.tint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    haptics.confirm()
                                    onPinClick()
                                },
                            )
                        }
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share), color = colors.textPrimary, fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        onClick = { showMoreMenu = false; onShareClick() },
                    )
                    if ((isOwnMessage || canModerateDelete) && onDeleteClick != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = Color(0xFFF87171), fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = Color(0xFFF87171),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onClick = { showMoreMenu = false; onDeleteClick() },
                        )
                    }
                    if (!isOwnMessage) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_report), color = Color(0xFFF87171), fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Flag,
                                    contentDescription = null,
                                    tint = Color(0xFFF87171),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onClick = { showMoreMenu = false; onReportClick() },
                        )
                        if (onBlockUser != null && authorId.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.profile_block_user), color = Color(0xFFF87171), fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Block,
                                        contentDescription = null,
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onBlockUser(authorId, authorDisplayName)
                                },
                            )
                        }
                        if (author != null && onIssueTimeoutClick != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.timeout_issue_title), color = Color(0xFFF87171), fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Gavel,
                                        contentDescription = null,
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onIssueTimeoutClick(author)
                                },
                            )
                        }
                        if (onModerateUserClick != null && authorId.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.mod_user_screen_title), color = colors.textPrimary, fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onModerateUserClick(authorId)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Animated Spoiler / NSFW Tap-to-Reveal Veil
        AnimatedVisibility(
            visible = isMasked,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            val maskLabel = when {
                attrs.isNSFW && attrs.isSpoiler -> stringResource(R.string.feed_mask_nsfw_spoiler)
                attrs.isNSFW -> stringResource(R.string.feed_mask_nsfw)
                else -> stringResource(R.string.feed_mask_spoiler)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2D2D2D))
                    .border(0.5.dp, colors.borderPrimary, RoundedCornerShape(8.dp))
                    .clickable { isContentRevealed = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.VisibilityOff,
                    contentDescription = maskLabel,
                    tint = colors.tint,
                    modifier = Modifier.size(18.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = maskLabel,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.feed_mask_subtitle),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Revealed Content Body
        AnimatedVisibility(
            visible = !isMasked,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasSensitiveContent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (attrs.isNSFW) {
                            FeedFlagPill(text = stringResource(R.string.feed_nsfw), color = colors.dangerRed)
                        }
                        if (attrs.isSpoiler) {
                            FeedFlagPill(text = stringResource(R.string.feed_spoiler).uppercase(), color = colors.tint)
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = stringResource(R.string.feed_hide),
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { isContentRevealed = false }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (bodyText.isNotBlank()) {
                    FeedRichMessageContent(
                        bodyText = bodyText,
                        onOpenLink = { url -> ExternalLinkUtils.openExternalUrl(context, url) },
                        isReply = attrs.isReply,
                        messageKey = message.id,
                    )
                }
            }
        }

        // Embedded Parent / Quoted Post Preview
        if (showParentEmbed && parentMessage != null) {
            ParentMessageEmbed(
                parent = parentMessage,
                showSpoilersByDefault = showSpoilersByDefault,
                onOpenPost = onOpenQuotedPost,
                onAuthorClick = onAuthorClick,
            )
        }

        // Engagement Actions Row with Comfortable Touch Targets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (isHearted) haptics.tap() else haptics.confirm()
                        onHeartClick()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = if (isHearted) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_heart),
                    tint = if (isHearted) Color(0xFFEF4444) else colors.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .scale(heartScale),
                )
                Text(
                    text = attrs.metrics.heartCount.toString(),
                    color = if (isHearted) Color(0xFFEF4444) else colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isHearted) FontWeight.SemiBold else FontWeight.Normal,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = { onOpenThread?.invoke() ?: onReplyClick() })
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.feed_replies),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = attrs.metrics.replyCount.toString(),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                )
            }

            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showReshareMenu = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = stringResource(R.string.feed_reshare),
                        tint = if (isReShared) colors.successGreen else colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = attrs.metrics.reShareCount.toString(),
                        color = if (isReShared) colors.successGreen else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isReShared) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                DropdownMenu(
                    expanded = showReshareMenu,
                    onDismissRequest = { showReshareMenu = false },
                    modifier = Modifier
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.feed_reshare), color = colors.textPrimary, fontSize = 13.sp) },
                        onClick = {
                            showReshareMenu = false
                            haptics.confirm()
                            onReshareClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_quote), color = colors.textPrimary, fontSize = 13.sp) },
                        onClick = { showReshareMenu = false; onQuoteClick() },
                    )
                }
            }
        }
    }
    if (showDivider) {
        HorizontalDivider(color = colors.borderPrimary)
    }
}

@Composable
private fun ParentMessageEmbed(
    parent: FeedMessage,
    showSpoilersByDefault: Boolean,
    onOpenPost: ((FeedMessage) -> Unit)?,
    onAuthorClick: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val parentAuthor = parent.relationships.users.data.firstOrNull()
    val parentAttrs = parentAuthor?.attributes
    val parentName = parentAttrs?.username?.takeIf { it.isNotBlank() } ?: stringResource(R.string.member_fallback_name)
    val parentHandle = parentAttrs?.slug?.takeIf { it.isNotBlank() } ?: "kurozora"
    val parentId = parentAuthor?.id.orEmpty()
    val parentAvatarColor = parseHexColor(parentAttrs?.profile?.backgroundColor, colors.tint)
    val parentAvatarUrl = parentAttrs?.profile.usableImageUrl()
    val parentTimestamp = formatRelativeOrMediumDate(parent.attributes.createdAtTimestamp)
    val parentIsMasked = parent.attributes.isNSFW || (parent.attributes.isSpoiler && !showSpoilersByDefault)
    val shape = RoundedCornerShape(10.dp)

    Surface(
        shape = shape,
        color = colors.bgSecondary.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(0.5.dp, colors.borderPrimary, shape)
            .clickable(enabled = onOpenPost != null || parentId.isNotBlank()) {
                if (onOpenPost != null) onOpenPost(parent) else onAuthorClick(parentId)
            },
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clickable(enabled = parentId.isNotBlank()) { onAuthorClick(parentId) },
            ) {
                KurozoraCircularPortrait(
                    name = parentName,
                    imageUrl = parentAvatarUrl,
                    primaryColor = parentAvatarColor,
                    size = 20.dp,
                )
                Text(
                    text = parentName,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (parentAttrs != null) {
                    UserBadgeShelf(
                        user = parentAttrs,
                        iconSize = 14.dp,
                        interactive = false,
                    )
                }
                Text(
                    text = isolateLtr("@$parentHandle"),
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (parentTimestamp.isNotEmpty()) {
                    Text(
                        text = "· $parentTimestamp",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (parentIsMasked) {
                val maskLabel = when {
                    parent.attributes.isNSFW && parent.attributes.isSpoiler -> stringResource(R.string.feed_mask_nsfw_spoiler)
                    parent.attributes.isNSFW -> stringResource(R.string.feed_mask_nsfw)
                    else -> stringResource(R.string.feed_mask_spoiler)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.bgTertiary.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = maskLabel,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Text(
                    text = remember(parent.id, parent.displayContent()) { FeedMarkdownPlainText.of(parent.displayContent()) }
                        .ifBlank { stringResource(R.string.feed_original_post) },
                    color = colors.textPrimary.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FeedFlagPill(
    text: String,
    color: Color,
) {
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
