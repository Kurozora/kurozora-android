package app.kurozora.ui.components.cards

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BookmarkBorder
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.contracts.FeedMessageExtras
import app.kurozora.core.feed.contracts.FeedPoll
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.displayContent
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.components.messages.FeedPollCard
import app.kurozora.ui.components.messages.FeedRichMessageContent
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kurozorakit.data.enums.FollowStatus
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.user.User
import java.time.Instant as JavaInstant
import java.time.ZoneId

private const val COLLAPSE_CHAR_LIMIT = 360
private const val COLLAPSE_LINE_LIMIT = 8

/** Pure-JVM helper deciding whether a long feed body should offer `"Show more"` / `"Show less"`. */
internal fun shouldCollapseFeedBody(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.length > COLLAPSE_CHAR_LIMIT) return true
    return trimmed.lineSequence().count() > COLLAPSE_LINE_LIMIT
}

/** Pure-JVM preview slice preserving clean word boundaries when collapsing long posts. */
internal fun collapsedPreviewText(text: String, maxChars: Int = COLLAPSE_CHAR_LIMIT): String {
    val lines = text.lines()
    val limitedLines = if (lines.size > COLLAPSE_LINE_LIMIT) {
        lines.take(COLLAPSE_LINE_LIMIT).joinToString("\n")
    } else {
        text
    }
    if (limitedLines.length <= maxChars) return limitedLines.trimEnd() + "…"
    val cut = limitedLines.lastIndexOf(' ', startIndex = maxChars)
    val end = if (cut > maxChars / 2) cut else maxChars
    return limitedLines.substring(0, end).trimEnd() + "…"
}

/**
 * Modular native Material 3 `FeedMessageCard` rendering directly from SDK `FeedMessage`.
 *
 * Sub-sections: [FeedCardHeader], [FeedSensitiveVeil], [FeedCardBody], [FeedCardQuote],
 * [FeedCardActions] (`48.dp` min targets, `colors.tint` active heart per K2, `0` counters kept
 * visible per K2, vertical rolling counters), and grouped [FeedCardMoreMenu].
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
    isBookmarked: Boolean = false,
    isFollowingAuthor: Boolean? = null,
    isMutedAuthor: Boolean = false,
    isMutedConversation: Boolean = false,
    isExpandableBody: Boolean = true,
    isSelectableBody: Boolean = false,
    extras: FeedMessageExtras? = null,
    onBookmarkClick: (() -> Unit)? = null,
    onViewActivityClick: (() -> Unit)? = null,
    onCopyLinkClick: (() -> Unit)? = null,
    onFollowClick: (() -> Unit)? = null,
    onMuteUserClick: (() -> Unit)? = null,
    onMuteConversationClick: (() -> Unit)? = null,
    onVotePollOption: ((Int) -> Unit)? = null,
    avatarGutterLayout: Boolean = true,
    threadConnectorAbove: Boolean = false,
    threadConnectorBelow: Boolean = false,
    threadConnectorColor: Color = Color.Transparent,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val haptics = rememberKurozoraHaptics()
    var isContentRevealed by rememberSaveable(message.id) { mutableStateOf(false) }
    var isBodyExpanded by rememberSaveable(message.id) { mutableStateOf(false) }
    val memoizedNowSec = remember(message.id) { System.currentTimeMillis() / 1000L }

    val attrs = message.attributes
    val author = message.relationships.users.data.firstOrNull()
    val authorAttrs = author?.attributes
    val authorId = author?.id.orEmpty()
    val authorHandle = authorAttrs?.slug?.takeIf { it.isNotBlank() } ?: "kurozora"
    val authorDisplayName = authorAttrs?.username?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.member_fallback_name)
    val avatarColor = parseHexColor(authorAttrs?.profile?.backgroundColor, colors.tint)
    val avatarUrl = authorAttrs?.profile.usableImageUrl()
    val isHearted = attrs.isHearted == true
    val isReShared = attrs.isReShared
    val hasSensitiveContent = attrs.isSpoiler || attrs.isNSFW
    val isMasked = (attrs.isNSFW || (attrs.isSpoiler && !showSpoilersByDefault)) && !isContentRevealed
    val bodyText = message.displayContent()
    val parentMessage = message.relationships.parent?.data?.firstOrNull()
    val timestampLabel = formatRelativeMemoizedDate(attrs.createdAtTimestamp, memoizedNowSec)
    val resolvedFollowing = isFollowingAuthor ?: (authorAttrs?.followStatus == FollowStatus.followed)

    val reshareRow: @Composable () -> Unit = {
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
    }

    val cardContent: @Composable (Boolean) -> Unit = { showHeaderAvatar ->
        FeedCardHeader(
            authorId = authorId,
            authorDisplayName = authorDisplayName,
            authorHandle = authorHandle,
            authorAttrs = authorAttrs,
            avatarUrl = avatarUrl,
            avatarColor = avatarColor,
            timestampLabel = timestampLabel,
            isPinned = attrs.isPinned,
            isEdited = extras?.isEdited == true,
            onAuthorClick = onAuthorClick,
            showAvatar = showHeaderAvatar,
        )

        AnimatedVisibility(
            visible = isMasked,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            FeedSensitiveVeil(
                isNsfw = attrs.isNSFW,
                isSpoiler = attrs.isSpoiler,
                onReveal = { isContentRevealed = true },
            )
        }

        AnimatedVisibility(
            visible = !isMasked,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            FeedCardBody(
                messageId = message.id,
                bodyText = bodyText,
                isReply = attrs.isReply,
                isNsfw = attrs.isNSFW,
                isSpoiler = attrs.isSpoiler,
                hasSensitiveContent = hasSensitiveContent,
                isExpandable = isExpandableBody,
                isExpanded = isBodyExpanded,
                isSelectable = isSelectableBody,
                poll = extras?.poll,
                onToggleExpanded = { isBodyExpanded = !isBodyExpanded },
                onHideSensitive = { isContentRevealed = false },
                onOpenLink = { url -> ExternalLinkUtils.openExternalUrl(context, url) },
                onVotePollOption = onVotePollOption,
            )
        }

        if (showParentEmbed && parentMessage != null) {
            FeedCardQuote(
                parent = parentMessage,
                nowEpochSeconds = memoizedNowSec,
                showSpoilersByDefault = showSpoilersByDefault,
                onOpenPost = onOpenQuotedPost,
                onAuthorClick = onAuthorClick,
            )
        }

        FeedCardActions(
            messageId = message.id,
            heartCount = attrs.metrics.heartCount,
            replyCount = attrs.metrics.replyCount,
            reShareCount = attrs.metrics.reShareCount,
            isHearted = isHearted,
            isReShared = isReShared,
            isPinned = attrs.isPinned,
            isBookmarked = isBookmarked,
            isOwnMessage = isOwnMessage,
            canModerateDelete = canModerateDelete,
            author = author,
            authorId = authorId,
            authorDisplayName = authorDisplayName,
            isFollowingAuthor = resolvedFollowing,
            isMutedAuthor = isMutedAuthor,
            isMutedConversation = isMutedConversation,
            onReplyClick = { onOpenThread?.invoke() ?: onReplyClick() },
            onReshareClick = onReshareClick,
            onQuoteClick = onQuoteClick,
            onHeartClick = {
                if (isHearted) haptics.tap() else haptics.confirm()
                onHeartClick()
            },
            onBookmarkClick = onBookmarkClick,
            onViewActivityClick = onViewActivityClick,
            onCopyLinkClick = onCopyLinkClick,
            onShareClick = onShareClick,
            onEditClick = onEditClick,
            onPinClick = onPinClick?.let { cb -> { haptics.confirm(); cb() } },
            onDeleteClick = onDeleteClick,
            onReportClick = onReportClick,
            onAuthorClick = onAuthorClick,
            onFollowClick = onFollowClick,
            onMuteUserClick = onMuteUserClick,
            onMuteConversationClick = onMuteConversationClick,
            onBlockUser = onBlockUser,
            onIssueTimeoutClick = onIssueTimeoutClick,
            onModerateUserClick = onModerateUserClick,
            compactStart = avatarGutterLayout,
        )
    }

    if (avatarGutterLayout) {
        val railColor = if (threadConnectorColor != Color.Transparent) threadConnectorColor else colors.borderPrimary
        Row(
            modifier = modifier
                .fillMaxWidth()
                .then(if (onOpenThread != null) Modifier.clickable { onOpenThread() } else Modifier)
                .drawBehind {
                    if (!threadConnectorAbove && !threadConnectorBelow) return@drawBehind
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val centerOffsetPx = 37.dp.toPx() // 16.dp start padding + half of 42.dp avatar
                    val centerX = if (isRtl) size.width - centerOffsetPx else centerOffsetPx
                    val avatarTopPx = 12.dp.toPx()
                    val avatarBottomPx = avatarTopPx + 42.dp.toPx()
                    val gapPx = 4.dp.toPx()
                    val strokePx = 2.dp.toPx()
                    if (threadConnectorAbove) {
                        val upperEnd = (avatarTopPx - gapPx).coerceAtLeast(0f)
                        if (upperEnd > 0f) {
                            drawLine(
                                color = railColor,
                                start = Offset(centerX, 0f),
                                end = Offset(centerX, upperEnd),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    if (threadConnectorBelow) {
                        val lowerStart = avatarBottomPx + gapPx
                        if (size.height > lowerStart) {
                            drawLine(
                                color = railColor,
                                start = Offset(centerX, lowerStart),
                                end = Offset(centerX, size.height),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clickable(enabled = authorId.isNotBlank()) { onAuthorClick(authorId) },
            ) {
                KurozoraCircularPortrait(
                    name = authorDisplayName,
                    imageUrl = avatarUrl,
                    primaryColor = avatarColor,
                    size = 42.dp,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                reshareRow()
                cardContent(false)
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .then(if (onOpenThread != null) Modifier.clickable { onOpenThread() } else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            reshareRow()
            cardContent(true)
        }
    }
    if (showDivider) {
        HorizontalDivider(color = colors.borderPrimary)
    }
}

@Composable
private fun FeedCardHeader(
    authorId: String,
    authorDisplayName: String,
    authorHandle: String,
    authorAttrs: User.Attributes?,
    avatarUrl: String?,
    avatarColor: Color,
    timestampLabel: String,
    isPinned: Boolean,
    isEdited: Boolean,
    onAuthorClick: (String) -> Unit,
    showAvatar: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = authorId.isNotBlank()) { onAuthorClick(authorId) },
        ) {
            if (showAvatar) {
                KurozoraCircularPortrait(
                    name = authorDisplayName,
                    imageUrl = avatarUrl,
                    primaryColor = avatarColor,
                    size = 42.dp,
                )
            }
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

        Column(horizontalAlignment = Alignment.End) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isPinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = stringResource(R.string.cd_pinned),
                        tint = colors.tint,
                        modifier = Modifier.size(13.dp),
                    )
                }
                if (timestampLabel.isNotEmpty()) {
                    Text(
                        text = timestampLabel,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (isEdited) {
                Text(
                    text = stringResource(R.string.feed_edited),
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FeedSensitiveVeil(
    isNsfw: Boolean,
    isSpoiler: Boolean,
    onReveal: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val maskLabel = when {
        isNsfw && isSpoiler -> stringResource(R.string.feed_mask_nsfw_spoiler)
        isNsfw -> stringResource(R.string.feed_mask_nsfw)
        else -> stringResource(R.string.feed_mask_spoiler)
    }
    val subtitle = stringResource(R.string.feed_mask_subtitle)
    val accent = if (isNsfw) colors.dangerRed else colors.tint
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(colors.bgTertiary)
            .border(0.5.dp, accent.copy(alpha = 0.45f), shape)
            .clickable(role = Role.Button, onClick = onReveal)
            .clearAndSetSemantics {
                contentDescription = "$maskLabel. $subtitle"
                onClick(label = subtitle) {
                    onReveal()
                    true
                }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Default.VisibilityOff,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = maskLabel,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun FeedCardBody(
    messageId: String,
    bodyText: String,
    isReply: Boolean,
    isNsfw: Boolean,
    isSpoiler: Boolean,
    hasSensitiveContent: Boolean,
    isExpandable: Boolean,
    isExpanded: Boolean,
    isSelectable: Boolean,
    poll: FeedPoll?,
    onToggleExpanded: () -> Unit,
    onHideSensitive: () -> Unit,
    onOpenLink: (String) -> Unit,
    onVotePollOption: ((Int) -> Unit)?,
) {
    val colors = LocalKurozoraColors.current
    val collapsible = isExpandable && shouldCollapseFeedBody(bodyText)
    val renderedBody = remember(bodyText, collapsible, isExpanded) {
        if (collapsible && !isExpanded) collapsedPreviewText(bodyText) else bodyText
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasSensitiveContent) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isNsfw) {
                    FeedFlagPill(text = stringResource(R.string.feed_nsfw), color = colors.dangerRed)
                }
                if (isSpoiler) {
                    FeedFlagPill(text = stringResource(R.string.feed_spoiler).uppercase(currentAppLocale()), color = colors.tint)
                }
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = stringResource(R.string.feed_hide),
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onHideSensitive)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
        if (renderedBody.isNotBlank()) {
            FeedRichMessageContent(
                bodyText = renderedBody,
                onOpenLink = onOpenLink,
                isReply = isReply,
                messageKey = messageId,
                isSelectable = isSelectable,
            )
            if (collapsible) {
                Text(
                    text = stringResource(if (isExpanded) R.string.feed_show_less else R.string.feed_show_more),
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onToggleExpanded)
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                )
            }
        }
        if (poll != null && poll.options.isNotEmpty()) {
            val pollTimeLabel = if (poll.isClosed) stringResource(R.string.feed_poll_closed) else ""
            FeedPollCard(
                options = poll.options.map { it.label },
                timeLeft = pollTimeLabel,
                votes = if (poll.showResults) poll.options.map { it.voteCount } else null,
                chosen = poll.votedOptionIndex,
                onVote = if (!poll.showResults) onVotePollOption else null,
            )
        }
    }
}

@Composable
private fun FeedCardActions(
    messageId: String,
    heartCount: Int,
    replyCount: Int,
    reShareCount: Int,
    isHearted: Boolean,
    isReShared: Boolean,
    isPinned: Boolean,
    isBookmarked: Boolean,
    isOwnMessage: Boolean,
    canModerateDelete: Boolean,
    author: User?,
    authorId: String,
    authorDisplayName: String,
    isFollowingAuthor: Boolean,
    isMutedAuthor: Boolean,
    isMutedConversation: Boolean,
    onReplyClick: () -> Unit,
    onReshareClick: () -> Unit,
    onQuoteClick: () -> Unit,
    onHeartClick: () -> Unit,
    onBookmarkClick: (() -> Unit)?,
    onViewActivityClick: (() -> Unit)?,
    onCopyLinkClick: (() -> Unit)?,
    onShareClick: () -> Unit,
    onEditClick: (() -> Unit)?,
    onPinClick: (() -> Unit)?,
    onDeleteClick: (() -> Unit)?,
    onReportClick: () -> Unit,
    onAuthorClick: (String) -> Unit,
    onFollowClick: (() -> Unit)?,
    onMuteUserClick: (() -> Unit)?,
    onMuteConversationClick: (() -> Unit)?,
    onBlockUser: ((userId: String, username: String) -> Unit)?,
    onIssueTimeoutClick: ((User) -> Unit)?,
    onModerateUserClick: ((userId: String) -> Unit)?,
    compactStart: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    var showReshareMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    var heartPopActive by remember(messageId) { mutableStateOf(false) }
    var previousHearted by remember(messageId) { mutableStateOf(isHearted) }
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Reply (`0` remains visible per K2)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onReplyClick)
                    .padding(start = if (compactStart) 2.dp else 10.dp, end = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.feed_replies),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                RollingCounterText(
                    count = replyCount,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Normal,
                )
            }

            // Re-share / Quote / Activity
            Box {
                val reshareTint = if (isReShared) colors.successGreen else colors.textSecondary
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { showReshareMenu = true }
                        .padding(horizontal = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = stringResource(R.string.feed_reshare),
                        tint = reshareTint,
                        modifier = Modifier.size(18.dp),
                    )
                    RollingCounterText(
                        count = reShareCount,
                        color = reshareTint,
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
                        text = {
                            Text(
                                text = stringResource(if (isReShared) R.string.feed_reshare_undo else R.string.feed_reshare),
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                            )
                        },
                        onClick = {
                            showReshareMenu = false
                            onReshareClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_quote), color = colors.textPrimary, fontSize = 13.sp) },
                        onClick = { showReshareMenu = false; onQuoteClick() },
                    )
                    if (onViewActivityClick != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feed_view_post_activity), color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = { showReshareMenu = false; onViewActivityClick() },
                        )
                    }
                }
            }

            // Heart (`colors.tint` active color & `0` visible per K2)
            val heartTint = if (isHearted) colors.tint else colors.textSecondary
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onHeartClick)
                    .semantics { selected = isHearted }
                    .padding(horizontal = 10.dp),
            ) {
                Icon(
                    imageVector = if (isHearted) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_heart),
                    tint = heartTint,
                    modifier = Modifier
                        .size(18.dp)
                        .scale(heartScale),
                )
                RollingCounterText(
                    count = heartCount,
                    color = heartTint,
                    fontWeight = if (isHearted) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBookmarkClick != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onBookmarkClick)
                        .semantics { selected = isBookmarked },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = stringResource(
                            if (isBookmarked) R.string.feed_bookmark_remove else R.string.feed_bookmark_add
                        ),
                        tint = if (isBookmarked) colors.tint else colors.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { showMoreMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                FeedCardMoreMenu(
                    expanded = showMoreMenu,
                    onDismiss = { showMoreMenu = false },
                    isOwnMessage = isOwnMessage,
                    canModerateDelete = canModerateDelete,
                    isPinned = isPinned,
                    isBookmarked = isBookmarked,
                    isFollowingAuthor = isFollowingAuthor,
                    isMutedAuthor = isMutedAuthor,
                    isMutedConversation = isMutedConversation,
                    author = author,
                    authorId = authorId,
                    authorDisplayName = authorDisplayName,
                    onAuthorClick = onAuthorClick,
                    onFollowClick = onFollowClick,
                    onMuteUserClick = onMuteUserClick,
                    onEditClick = onEditClick,
                    onPinClick = onPinClick,
                    onBookmarkClick = onBookmarkClick,
                    onMuteConversationClick = onMuteConversationClick,
                    onViewActivityClick = onViewActivityClick,
                    onCopyLinkClick = onCopyLinkClick,
                    onShareClick = onShareClick,
                    onDeleteClick = onDeleteClick,
                    onReportClick = onReportClick,
                    onBlockUser = onBlockUser,
                    onIssueTimeoutClick = onIssueTimeoutClick,
                    onModerateUserClick = onModerateUserClick,
                )
            }
        }
    }
}

@Composable
private fun RollingCounterText(
    count: Int,
    color: Color,
    fontWeight: FontWeight,
) {
    AnimatedContent(
        targetState = count.coerceAtLeast(0),
        transitionSpec = {
            if (targetState > initialState) {
                (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
            } else {
                (slideInVertically { -it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
            }
        },
        label = "feed_counter_roll",
    ) { value ->
        Text(
            text = value.toString(),
            color = color,
            fontSize = 12.sp,
            fontWeight = fontWeight,
            maxLines = 1,
        )
    }
}

@Composable
private fun FeedCardMoreMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isOwnMessage: Boolean,
    canModerateDelete: Boolean,
    isPinned: Boolean,
    isBookmarked: Boolean,
    isFollowingAuthor: Boolean,
    isMutedAuthor: Boolean,
    isMutedConversation: Boolean,
    author: User?,
    authorId: String,
    authorDisplayName: String,
    onAuthorClick: (String) -> Unit,
    onFollowClick: (() -> Unit)?,
    onMuteUserClick: (() -> Unit)?,
    onEditClick: (() -> Unit)?,
    onPinClick: (() -> Unit)?,
    onBookmarkClick: (() -> Unit)?,
    onMuteConversationClick: (() -> Unit)?,
    onViewActivityClick: (() -> Unit)?,
    onCopyLinkClick: (() -> Unit)?,
    onShareClick: () -> Unit,
    onDeleteClick: (() -> Unit)?,
    onReportClick: () -> Unit,
    onBlockUser: ((userId: String, username: String) -> Unit)?,
    onIssueTimeoutClick: ((User) -> Unit)?,
    onModerateUserClick: ((userId: String) -> Unit)?,
) {
    val colors = LocalKurozoraColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
    ) {
        // Group 1: User actions
        if (!isOwnMessage && onFollowClick != null && authorId.isNotBlank()) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(if (isFollowingAuthor) R.string.feed_unfollow_user else R.string.feed_follow_user),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                    )
                },
                leadingIcon = {
                    Icon(
                        if (isFollowingAuthor) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                },
                onClick = { onDismiss(); onFollowClick() },
            )
        }
        if (authorId.isNotBlank()) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_profile), color = colors.textPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Person, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onAuthorClick(authorId) },
            )
        }
        if (!isOwnMessage && onMuteUserClick != null && authorId.isNotBlank()) {
            DropdownMenuItem(
                text = {
                    Text(
                        if (isMutedAuthor) "${stringResource(R.string.feed_mute_user)} ✓" else stringResource(R.string.feed_mute_user),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                    )
                },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onMuteUserClick() },
            )
        }

        HorizontalDivider(color = colors.borderPrimary)

        // Group 2: Post actions
        if (isOwnMessage && onEditClick != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit), color = colors.textPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onEditClick() },
            )
        }
        if (isOwnMessage && onPinClick != null) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(if (isPinned) R.string.action_unpin else R.string.action_pin),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.PushPin, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onPinClick() },
            )
        }
        if (onBookmarkClick != null) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(if (isBookmarked) R.string.feed_bookmark_remove else R.string.feed_bookmark_add),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                    )
                },
                leadingIcon = {
                    Icon(
                        if (isBookmarked) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        tint = if (isBookmarked) colors.tint else colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                },
                onClick = { onDismiss(); onBookmarkClick() },
            )
        }
        if (onMuteConversationClick != null) {
            DropdownMenuItem(
                text = {
                    Text(
                        if (isMutedConversation) "${stringResource(R.string.feed_mute_conversation)} ✓" else stringResource(R.string.feed_mute_conversation),
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.NotificationsOff, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onMuteConversationClick() },
            )
        }
        if (onViewActivityClick != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.feed_view_post_activity), color = colors.textPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Insights, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onViewActivityClick() },
            )
        }

        HorizontalDivider(color = colors.borderPrimary)

        // Group 3: Link & Share
        if (onCopyLinkClick != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.feed_copy_link), color = colors.textPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onCopyLinkClick() },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_share), color = colors.textPrimary, fontSize = 13.sp) },
            leadingIcon = {
                Icon(Icons.Default.Share, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
            },
            onClick = { onDismiss(); onShareClick() },
        )

        // Group 4: Safety & Moderation
        if (((isOwnMessage || canModerateDelete) && onDeleteClick != null) || !isOwnMessage) {
            HorizontalDivider(color = colors.borderPrimary)
        }
        if ((isOwnMessage || canModerateDelete) && onDeleteClick != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete), color = colors.dangerRed, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onDeleteClick() },
            )
        }
        if (!isOwnMessage) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_report), color = colors.dangerRed, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                },
                onClick = { onDismiss(); onReportClick() },
            )
            if (onBlockUser != null && authorId.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.profile_block_user), color = colors.dangerRed, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Block, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                    },
                    onClick = { onDismiss(); onBlockUser(authorId, authorDisplayName) },
                )
            }
            if (author != null && onIssueTimeoutClick != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.timeout_issue_title), color = colors.dangerRed, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Gavel, contentDescription = null, tint = colors.dangerRed, modifier = Modifier.size(16.dp))
                    },
                    onClick = { onDismiss(); onIssueTimeoutClick(author) },
                )
            }
            if (onModerateUserClick != null && authorId.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mod_user_screen_title), color = colors.textPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    },
                    onClick = { onDismiss(); onModerateUserClick(authorId) },
                )
            }
        }
    }
}

@Composable
private fun FeedCardQuote(
    parent: FeedMessage,
    nowEpochSeconds: Long,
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
    val parentTimestamp = formatRelativeMemoizedDate(parent.attributes.createdAtTimestamp, nowEpochSeconds)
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
                        .background(colors.bgTertiary.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = null,
                        tint = if (parent.attributes.isNSFW) colors.dangerRed else colors.tint,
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

@Composable
private fun formatRelativeMemoizedDate(epochSeconds: Long, nowEpochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val diff = (nowEpochSeconds - epochSeconds).coerceAtLeast(0L)
    return when {
        diff < 60L -> stringResource(R.string.time_just_now)
        diff < 3600L -> stringResource(R.string.time_minutes_short, (diff / 60L).toInt())
        diff < 86_400L -> stringResource(R.string.time_hours_short, (diff / 3600L).toInt())
        diff < 7 * 86_400L -> stringResource(R.string.time_days_short, (diff / 86_400L).toInt())
        else -> {
            val locale = currentAppLocale()
            val millis = epochSeconds * 1000L
            runCatching {
                val date = JavaInstant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                formatDisplayDate(kotlinx.datetime.LocalDate(date.year, date.monthValue, date.dayOfMonth), locale)
            }.getOrNull().orEmpty()
        }
    }
}
