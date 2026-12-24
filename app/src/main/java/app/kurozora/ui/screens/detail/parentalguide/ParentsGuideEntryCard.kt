package app.kurozora.ui.screens.detail.parentalguide

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.components.InlineTranslateActionRow
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.rememberInlineTranslation
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.parentalguide.ParentalGuideEntry
import kotlin.time.Duration.Companion.seconds

private const val COLLAPSED_REASON_MAX_LINES = 6

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParentalGuideEntryRow(
    entry: ParentalGuideEntry,
    isOwnEntry: Boolean,
    isSpoilerRevealed: Boolean,
    onToggleSpoiler: () -> Unit,
    onVoteHelpful: () -> Unit,
    onVoteUnhelpful: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onReportClick: () -> Unit,
    canModerateDelete: Boolean = false,
    onIssueTimeoutClick: ((userId: String) -> Unit)? = null,
    onModerateUserClick: ((userId: String) -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val clipboardManager = LocalClipboardManager.current
    val topBannerState = LocalTopBannerState.current
    val attrs = entry.attributes
    val severityColor = parentalGuideSeverityColor(attrs.rating, colors)
    val votedHelpful = attrs.isHelpful == true
    val votedUnhelpful = attrs.isHelpful == false
    var isMenuOpen by remember(entry.id) { mutableStateOf(false) }
    var isTextExpanded by remember(entry.id) { mutableStateOf(false) }
    var hasTextOverflow by remember(entry.id) { mutableStateOf(false) }

    val rawReason = attrs.reason?.takeIf { it.isNotBlank() }
    val fallbackRatedText = stringResource(R.string.pg_rated_fmt, attrs.rating.displayName)
    val copiedMessage = stringResource(R.string.pg_entry_copied)
    val relativeAge = remember(attrs.createdAtTimestamp) {
        formatRelativeEntryAge(attrs.createdAtTimestamp)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
    ) {
        // Leading severity accent strip
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(severityColor)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Metadata Header: Severity + Frequency + Depiction + Spoiler + Relative Age
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Severity pill
                    Row(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(severityColor.copy(alpha = 0.16f))
                            .border(1.dp, severityColor.copy(alpha = 0.35f), KurozoraDimens.ShapeFull)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = parentalGuideSeverityIcon(attrs.rating),
                            contentDescription = null,
                            tint = severityColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = attrs.rating.displayName,
                            color = severityColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Frequency pill with icon
                    attrs.frequency?.let { freq ->
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(colors.bgPrimary)
                                .border(1.dp, colors.borderPrimary.copy(alpha = 0.6f), KurozoraDimens.ShapeFull)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = parentalGuideFrequencyIcon(freq),
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = freq.displayName,
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Depiction pill with icon
                    if (attrs.category.supportsDepiction) {
                        attrs.depiction?.let { dep ->
                            Row(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeFull)
                                    .background(colors.bgPrimary)
                                    .border(1.dp, colors.borderPrimary.copy(alpha = 0.6f), KurozoraDimens.ShapeFull)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = parentalGuideDepictionIcon(dep),
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = dep.displayName,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Spoiler badge (tappable to re-hide when revealed)
                    if (attrs.isSpoiler && isSpoilerRevealed) {
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(colors.tint.copy(alpha = 0.14f))
                                .clickable {
                                    haptics.tap()
                                    onToggleSpoiler()
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.pg_spoiler_badge),
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (relativeAge != null) {
                    Text(
                        text = relativeAge,
                        color = colors.textSecondary.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 8.dp, top = 2.dp)
                    )
                }
            }

            // Body with Animated Spoiler Veil
            val isHiddenBySpoiler = attrs.isSpoiler && !isSpoilerRevealed
            AnimatedContent(
                targetState = isHiddenBySpoiler,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "pg-spoiler-veil-${entry.id}"
            ) { hidden ->
                if (hidden) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        colors.bgTertiary,
                                        colors.tint.copy(alpha = 0.10f),
                                        colors.bgTertiary,
                                    )
                                )
                            )
                            .border(1.dp, colors.tint.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .clickable {
                                haptics.tap()
                                onToggleSpoiler()
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(colors.tint.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.pg_spoiler_tap_reveal),
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    if (rawReason != null) {
                        val entryTranslation = rememberInlineTranslation(originalText = rawReason)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = entryTranslation.displayedText,
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                maxLines = if (isTextExpanded) Int.MAX_VALUE else COLLAPSED_REASON_MAX_LINES,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { result ->
                                    if (!isTextExpanded) {
                                        hasTextOverflow = result.hasVisualOverflow
                                    }
                                }
                            )
                            if (hasTextOverflow || isTextExpanded) {
                                Text(
                                    text = stringResource(
                                        if (isTextExpanded) R.string.pg_show_less else R.string.pg_show_more
                                    ),
                                    color = colors.tint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(KurozoraDimens.ShapeMd)
                                        .clickable {
                                            haptics.tap()
                                            isTextExpanded = !isTextExpanded
                                        }
                                        .padding(vertical = 2.dp)
                                )
                            }
                            InlineTranslateActionRow(
                                controller = entryTranslation,
                                translateLabelRes = R.string.translate_entry,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    } else {
                        Text(
                            text = fallbackRatedText,
                            color = colors.textPrimary,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.borderPrimary.copy(alpha = 0.45f))

            // Footer: Helpful / Unhelpful + Overflow Menu (Edit / Delete for own, Copy / Report)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(if (votedHelpful) colors.tint.copy(alpha = 0.16f) else colors.bgPrimary.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                if (votedHelpful) colors.tint.copy(alpha = 0.5f) else colors.borderPrimary.copy(alpha = 0.5f),
                                RoundedCornerShape(50.dp)
                            )
                            .clickable {
                                haptics.confirm()
                                onVoteHelpful()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (votedHelpful) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = stringResource(R.string.review_helpful),
                            tint = if (votedHelpful) colors.tint else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${attrs.helpfulCount}",
                            color = if (votedHelpful) colors.tint else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (votedHelpful) FontWeight.Bold else FontWeight.Medium
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(if (votedUnhelpful) colors.tint.copy(alpha = 0.16f) else colors.bgPrimary.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                if (votedUnhelpful) colors.tint.copy(alpha = 0.5f) else colors.borderPrimary.copy(alpha = 0.5f),
                                RoundedCornerShape(50.dp)
                            )
                            .clickable {
                                haptics.tap()
                                onVoteUnhelpful()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (votedUnhelpful) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                            contentDescription = stringResource(R.string.review_unhelpful),
                            tint = if (votedUnhelpful) colors.tint else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${attrs.unhelpfulCount}",
                            color = if (votedUnhelpful) colors.tint else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (votedUnhelpful) FontWeight.Bold else FontWeight.Medium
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
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = isMenuOpen,
                        onDismissRequest = { isMenuOpen = false },
                        containerColor = colors.bgSecondary
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_copy),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                isMenuOpen = false
                                haptics.tap()
                                clipboardManager.setText(AnnotatedString(rawReason ?: fallbackRatedText))
                                topBannerState?.showSuccess(copiedMessage, duration = 2.seconds)
                            }
                        )

                        if (isOwnEntry) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_edit),
                                        color = colors.textPrimary,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        tint = colors.tint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isMenuOpen = false
                                    haptics.tap()
                                    onEditClick()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_delete),
                                        color = colors.dangerRed,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = colors.dangerRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isMenuOpen = false
                                    haptics.tap()
                                    onDeleteClick()
                                }
                            )
                        }
                        if (!isOwnEntry) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_report),
                                        color = colors.dangerRed,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Flag,
                                        contentDescription = null,
                                        tint = colors.dangerRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    isMenuOpen = false
                                    haptics.tap()
                                    onReportClick()
                                }
                            )
                            if (canModerateDelete) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.action_delete),
                                            color = colors.dangerRed,
                                            fontSize = 13.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = null,
                                            tint = colors.dangerRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        isMenuOpen = false
                                        haptics.tap()
                                        onDeleteClick()
                                    }
                                )
                            }
                            if (onIssueTimeoutClick != null && attrs.userID.isNotBlank()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.timeout_issue_title),
                                            color = colors.dangerRed,
                                            fontSize = 13.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Gavel,
                                            contentDescription = null,
                                            tint = colors.dangerRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        isMenuOpen = false
                                        haptics.tap()
                                        onIssueTimeoutClick(attrs.userID)
                                    }
                                )
                            }
                            if (onModerateUserClick != null && attrs.userID.isNotBlank()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.mod_user_screen_title),
                                            color = colors.textPrimary,
                                            fontSize = 13.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Shield,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        isMenuOpen = false
                                        haptics.tap()
                                        onModerateUserClick(attrs.userID)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
