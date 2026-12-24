package app.kurozora.ui.components.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.InlineTranslateActionRow
import app.kurozora.ui.components.InlineTranslationController
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.KurozoraStarRating
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.components.rememberInlineTranslation
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.review.Review
import kotlin.time.Duration.Companion.seconds

/**
 * Default number of collapsed body lines for every [ReviewCard] so all cards share
 * identical height across carousels, grids, and vertical lists.
 */
const val DEFAULT_COLLAPSED_REVIEW_BODY_LINES: Int = 2

/**
 * Controls how tapping "More" on an overflowing [ReviewCard] reveals the full review.
 */
enum class ReviewExpandMode {
    /** Smoothly expands/collapses the review text inline inside the card (vertical lists & grids). */
    Inline,

    /** Keeps the card at its uniform height and opens a bottom sheet with the full review (horizontal carousels). */
    BottomSheet,
}

/**
 * `ReviewCard` rendering directly from `kurozorakit.data.models.review.Review`.
 *
 * Uses a fixed-slot vertical layout so every collapsed card has the exact same height
 * regardless of body length, spoiler state, or whether [InlineTranslateActionRow] / `More`
 * is visible.
 */
@Composable
fun ReviewCard(
    review: Review,
    isSpoilerDismissed: Boolean,
    onDismissSpoiler: () -> Unit,
    onReportClick: (() -> Unit)? = null,
    onAuthorClick: ((String) -> Unit)? = null,
    isOwnReview: Boolean = false,
    onVoteHelpful: (() -> Unit)? = null,
    onVoteUnhelpful: (() -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
    onBlockUser: ((userId: String, username: String) -> Unit)? = null,
    canModerateDelete: Boolean = false,
    onElevateToggleClick: (() -> Unit)? = null,
    onIssueTimeoutClick: ((userId: String) -> Unit)? = null,
    onModerateUserClick: ((userId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    collapsedBodyLines: Int = DEFAULT_COLLAPSED_REVIEW_BODY_LINES,
    expandMode: ReviewExpandMode = ReviewExpandMode.Inline,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val locale = currentAppLocale()
    val density = LocalDensity.current
    val clipboardManager = LocalClipboardManager.current
    val topBannerState = LocalTopBannerState.current
    val copiedMessage = stringResource(R.string.review_copied)
    val attrs = review.attributes
    val author = review.relationships?.users?.data?.firstOrNull()
    val authorAttrs = author?.attributes
    val authorDisplayName = authorAttrs?.username?.takeIf { it.isNotBlank() } ?: stringResource(R.string.member_fallback_name)
    val authorId = author?.id.orEmpty()
    val avatarUrl = authorAttrs?.profile.usableImageUrl()
    val avatarColor = parseHexColor(authorAttrs?.profile?.backgroundColor, colors.tint)
    val recentlyLabel = stringResource(R.string.time_recently)
    val dateLabel = remember(attrs.createdAt, locale, recentlyLabel) {
        formatDisplayDate(attrs.createdAt, locale) ?: recentlyLabel
    }
    val rawDescription = attrs.description?.takeIf { it.isNotBlank() }
    val fallbackRatedText = stringResource(R.string.review_rated_stars_fmt, String.format(locale, "%.1f", attrs.score))
    val reviewTranslation = rawDescription?.let { rememberInlineTranslation(originalText = it) }
    val displayedBodyText = reviewTranslation?.displayedText ?: fallbackRatedText
    val isSpoilerHidden = attrs.isSpoiler && !isSpoilerDismissed
    val effectiveCollapsedLines = collapsedBodyLines.coerceAtLeast(1)
    val collapsedBodyHeight = with(density) { (19.sp * effectiveCollapsedLines).toDp() } + 2.dp
    val auxRowHeight = with(density) { 22.sp.toDp() }.coerceAtLeast(24.dp)

    val votedHelpful = attrs.isHelpful == true
    val votedUnhelpful = attrs.isHelpful == false
    var isMenuOpen by remember { mutableStateOf(false) }
    var isInlineExpanded by remember(review.id) { mutableStateOf(false) }
    var isDetailSheetOpen by remember(review.id) { mutableStateOf(false) }
    var hasBodyOverflow by remember(review.id, displayedBodyText, effectiveCollapsedLines) {
        mutableStateOf(false)
    }
    val isExpandedInline = expandMode == ReviewExpandMode.Inline && isInlineExpanded
    val showMoreLess = !isSpoilerHidden && (isExpandedInline || hasBodyOverflow)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .animateContentSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Author Header Slot (fixed minimum height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = onAuthorClick != null && authorId.isNotBlank()) {
                        onAuthorClick?.invoke(authorId)
                    },
            ) {
                KurozoraCircularPortrait(
                    name = authorDisplayName,
                    imageUrl = avatarUrl,
                    primaryColor = avatarColor,
                    size = 36.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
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
                        text = dateLabel,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 2. Rating & Recommendation Slot (fixed minimum height)
        Row(
            modifier = Modifier.heightIn(min = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KurozoraStarRating(
                score = attrs.score,
                starSize = 15.dp,
            )
            attrs.recommendation?.let { rec ->
                Text(
                    text = rec.displayName,
                    color = colors.tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (attrs.isElevated) {
                Text(
                    text = stringResource(R.string.mod_community_pick_badge),
                    color = colors.tint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.tint.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        // 3. Body Slot (uniform collapsed height for spoiler, short text, long text, and fallback)
        Box(
            modifier = if (isExpandedInline) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = collapsedBodyHeight)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(collapsedBodyHeight)
            },
            contentAlignment = if (isSpoilerHidden) Alignment.Center else Alignment.TopStart,
        ) {
            if (isSpoilerHidden) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgPrimary)
                        .border(1.dp, colors.tint.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                        .clickable(onClick = onDismissSpoiler)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.review_spoiler_warning),
                        color = colors.tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = displayedBodyText,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    minLines = effectiveCollapsedLines,
                    maxLines = if (isExpandedInline) Int.MAX_VALUE else effectiveCollapsedLines,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layoutResult ->
                        if (!isExpandedInline) {
                            hasBodyOverflow = layoutResult.hasVisualOverflow
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 4. Fixed-Height Auxiliary Row (Translate on left, More/Less on right — always reserves height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(auxRowHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (!isSpoilerHidden && reviewTranslation != null) {
                    InlineTranslateActionRow(
                        controller = reviewTranslation,
                        translateLabelRes = R.string.translate_review,
                    )
                }
            }
            if (showMoreLess) {
                Text(
                    text = if (isExpandedInline) {
                        stringResource(R.string.action_less)
                    } else {
                        stringResource(R.string.action_more)
                    },
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button) {
                            haptics.tap()
                            when (expandMode) {
                                ReviewExpandMode.Inline -> isInlineExpanded = !isInlineExpanded
                                ReviewExpandMode.BottomSheet -> isDetailSheetOpen = true
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }

        // 5. Footer Action Slot (Helpful / Unhelpful + Overflow Menu)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(if (votedHelpful) colors.tint.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable(enabled = onVoteHelpful != null) {
                            haptics.confirm()
                            onVoteHelpful?.invoke()
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (votedHelpful) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = stringResource(R.string.review_helpful),
                        tint = colors.tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${attrs.helpfulCount}",
                        color = if (votedHelpful) colors.tint else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (votedHelpful) FontWeight.Bold else FontWeight.Medium,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(if (votedUnhelpful) colors.tint.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable(enabled = onVoteUnhelpful != null) {
                            haptics.tap()
                            onVoteUnhelpful?.invoke()
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (votedUnhelpful) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                        contentDescription = stringResource(R.string.review_unhelpful),
                        tint = colors.tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${attrs.unhelpfulCount}",
                        color = if (votedUnhelpful) colors.tint else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (votedUnhelpful) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            isMenuOpen = true
                        }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = isMenuOpen,
                    onDismissRequest = { isMenuOpen = false },
                    containerColor = colors.bgSecondary,
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_copy),
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            isMenuOpen = false
                            haptics.tap()
                            clipboardManager.setText(AnnotatedString(rawDescription ?: fallbackRatedText))
                            topBannerState?.showSuccess(copiedMessage, duration = 2.seconds)
                        },
                    )
                    if (isOwnReview && onEditClick != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_edit),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onEditClick()
                            },
                        )
                    }
                    if ((isOwnReview || canModerateDelete) && onDeleteClick != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    color = colors.dangerRed,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = colors.dangerRed,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onDeleteClick()
                            },
                        )
                    }
                    if (onElevateToggleClick != null && !attrs.description.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(
                                        if (attrs.isElevated) R.string.mod_remove_elevate_review
                                        else R.string.mod_elevate_review
                                    ),
                                    color = colors.tint,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.StarOutline,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onElevateToggleClick()
                            },
                        )
                    }
                    if (!isOwnReview && onReportClick != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_report),
                                    color = colors.dangerRed,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Flag,
                                    contentDescription = null,
                                    tint = colors.dangerRed,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onReportClick()
                            },
                        )
                    }
                    if (!isOwnReview && onBlockUser != null && authorId.isNotBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.profile_block_user),
                                    color = colors.dangerRed,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    tint = colors.dangerRed,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onBlockUser(authorId, authorDisplayName)
                            },
                        )
                    }
                    if (!isOwnReview && onIssueTimeoutClick != null && authorId.isNotBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.timeout_issue_title),
                                    color = colors.dangerRed,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Gavel,
                                    contentDescription = null,
                                    tint = colors.dangerRed,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onIssueTimeoutClick(authorId)
                            },
                        )
                    }
                    if (!isOwnReview && onModerateUserClick != null && authorId.isNotBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.mod_user_screen_title),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                onModerateUserClick(authorId)
                            },
                        )
                    }
                }
            }
        }
    }

    if (expandMode == ReviewExpandMode.BottomSheet && isDetailSheetOpen) {
        ReviewDetailBottomSheet(
            review = review,
            authorDisplayName = authorDisplayName,
            authorId = authorId,
            avatarUrl = avatarUrl,
            avatarColor = avatarColor,
            dateLabel = dateLabel,
            displayedBodyText = displayedBodyText,
            reviewTranslation = reviewTranslation,
            votedHelpful = votedHelpful,
            votedUnhelpful = votedUnhelpful,
            onDismiss = { isDetailSheetOpen = false },
            onAuthorClick = if (onAuthorClick != null && authorId.isNotBlank()) {
                {
                    isDetailSheetOpen = false
                    onAuthorClick(authorId)
                }
            } else {
                null
            },
            onVoteHelpful = onVoteHelpful,
            onVoteUnhelpful = onVoteUnhelpful,
            onCopyClick = {
                haptics.tap()
                clipboardManager.setText(AnnotatedString(rawDescription ?: fallbackRatedText))
                topBannerState?.showSuccess(copiedMessage, duration = 2.seconds)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewDetailBottomSheet(
    review: Review,
    authorDisplayName: String,
    authorId: String,
    avatarUrl: String?,
    avatarColor: Color,
    dateLabel: String,
    displayedBodyText: String,
    reviewTranslation: InlineTranslationController?,
    votedHelpful: Boolean,
    votedUnhelpful: Boolean,
    onDismiss: () -> Unit,
    onAuthorClick: (() -> Unit)?,
    onVoteHelpful: (() -> Unit)?,
    onVoteUnhelpful: (() -> Unit)?,
    onCopyClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val attrs = review.attributes
    val authorAttrs = review.relationships?.users?.data?.firstOrNull()?.attributes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgPrimary,
        contentColor = colors.textPrimary,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = onAuthorClick != null && authorId.isNotBlank()) {
                            onAuthorClick?.invoke()
                        },
                ) {
                    KurozoraCircularPortrait(
                        name = authorDisplayName,
                        imageUrl = avatarUrl,
                        primaryColor = avatarColor,
                        size = 40.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = authorDisplayName,
                                color = colors.textPrimary,
                                fontSize = 15.sp,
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
                            text = dateLabel,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.textSecondary,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KurozoraStarRating(
                    score = attrs.score,
                    starSize = 16.dp,
                )
                attrs.recommendation?.let { rec ->
                    Text(
                        text = rec.displayName,
                        color = colors.tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = displayedBodyText,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (reviewTranslation != null) {
                    InlineTranslateActionRow(
                        controller = reviewTranslation,
                        translateLabelRes = R.string.translate_review,
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(if (votedHelpful) colors.tint.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable(enabled = onVoteHelpful != null) {
                                haptics.confirm()
                                onVoteHelpful?.invoke()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (votedHelpful) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = stringResource(R.string.review_helpful),
                            tint = colors.tint,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${attrs.helpfulCount}",
                            color = if (votedHelpful) colors.tint else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (votedHelpful) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(if (votedUnhelpful) colors.tint.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable(enabled = onVoteUnhelpful != null) {
                                haptics.tap()
                                onVoteUnhelpful?.invoke()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (votedUnhelpful) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                            contentDescription = stringResource(R.string.review_unhelpful),
                            tint = colors.tint,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${attrs.unhelpfulCount}",
                            color = if (votedUnhelpful) colors.tint else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (votedUnhelpful) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .clickable(onClick = onCopyClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_copy),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
