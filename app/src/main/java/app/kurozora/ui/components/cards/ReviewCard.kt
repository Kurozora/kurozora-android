package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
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
 * `ReviewCard` rendering directly from `kurozorakit.data.models.review.Review`.
 *
 * Preserves all Phase 4 interactive actions (`Helpful`/`Unhelpful`, `Edit`, `Delete`, `Report`,
 * spoiler reveal) with a crisp `36.dp` author avatar, formatted display date,
 * [KurozoraStarRating], and optional [maxBodyLines] clamping for balanced horizontal shelves.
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
    modifier: Modifier = Modifier,
    maxBodyLines: Int = Int.MAX_VALUE,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val locale = currentAppLocale()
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
    val votedHelpful = attrs.isHelpful == true
    val votedUnhelpful = attrs.isHelpful == false
    var isMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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

        Row(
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
        }

        if (attrs.isSpoiler && !isSpoilerDismissed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.tint.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                    .clickable(onClick = onDismissSpoiler)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.review_spoiler_warning),
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else {
            if (rawDescription != null) {
                val reviewTranslation = rememberInlineTranslation(originalText = rawDescription)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = reviewTranslation.displayedText,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        maxLines = maxBodyLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    InlineTranslateActionRow(
                        controller = reviewTranslation,
                        translateLabelRes = R.string.translate_review,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else {
                Text(
                    text = fallbackRatedText,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = maxBodyLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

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
                    if (isOwnReview && onDeleteClick != null) {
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
                }
            }
        }
    }
}
