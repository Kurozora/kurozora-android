package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.components.KurozoraPosterRatingBadge
import app.kurozora.ui.components.KurozoraReminderPillButton
import app.kurozora.ui.components.LibraryStatusPillButton
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.game.Game

/**
 * `GameCard` rendering directly from `kurozorakit.data.models.game.Game` matching `kurozora-android`'s
 * signature Apple App-Store-inspired square (`1:1`, `16.dp` radius) lockup aesthetic:
 * - `List` & `Detailed`: Transparent horizontal `Row` (`116.dp+` height) with `100×100dp` `16.dp`-radius
 *   square icon on the left and title, synopsis, rating/edition meta, and `LibraryStatusPillButton` on the right.
 * - `Compact`: Pure `1:1` square (`16.dp` radius) artwork for Library / Favorites / Reminders / Profile grids.
 * - `Big`: Full-bleed `1:1` (`16.dp` radius) square Game showcase card with bottom scrim, centered title,
 *   Library/Reminder pill, and compact subtitle.
 * - `Banner`: 16:9 widescreen hero showcase card delegating to [SdkMediaCardLayout].
 */
@Composable
fun GameCard(
    game: Game,
    libraryStatus: KKLibrary.Status,
    onStatusSelected: (KKLibrary.Status) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewMode: MediaCardViewMode = MediaCardViewMode.List,
    relationLabel: String? = null,
    topTitle: String? = relationLabel,
    expectedDateText: String? = null,
    isReminded: Boolean = game.attributes.library?.isReminded == true,
    onReminderClick: (() -> Unit)? = null,
    showCompactTitle: Boolean = false,
    ownerStatusLabel: String? = null,
) {
    val colors = LocalKurozoraColors.current
    val attrs = game.attributes
    val primaryColor = parseHexColor(attrs.poster?.backgroundColor ?: attrs.banner?.backgroundColor, Color(0xFF0284C7))
    val secondaryColor = Color(0xFF0C4A6E)
    val accentColor = parseHexColor(attrs.poster?.textColor1, Color(0xFFF59E0B))
    val posterUrl = attrs.poster.usableImageUrl()
    val bannerUrl = attrs.banner.usableImageUrl()
    val score = attrs.stats?.ratingAverage ?: 0.0
    val synopsisText = attrs.synopsis?.takeIf { it.isNotBlank() }
        ?: attrs.genres?.take(3)?.joinToString(", ").orEmpty()
    val ratingMeta = listOfNotNull(
        attrs.tvRating.name.takeIf { it.isNotBlank() && !it.equals("NR", ignoreCase = true) },
        attrs.type.name.takeIf { it.isNotBlank() },
        attrs.editionCount.takeIf { it > 1 }?.let { "$it Editions" },
    ).joinToString(" · ")
        .ifBlank { attrs.tvRating.name }

    when (viewMode) {
        MediaCardViewMode.List, MediaCardViewMode.Detailed -> {
            Row(
                modifier = modifier
                    .width(300.dp)
                    .heightIn(min = 116.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(100.dp)) {
                    KurozoraPosterArtwork(
                        title = attrs.title,
                        posterUrl = posterUrl,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        accentColor = accentColor,
                        isBookCover = false,
                        cornerRadius = 16.dp,
                        modifier = Modifier.matchParentSize()
                    )
                    KurozoraPosterRatingBadge(
                        score = score,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 100.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (!topTitle.isNullOrBlank()) {
                            Text(
                                text = topTitle,
                                color = colors.tint,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = attrs.title.ifBlank { "Untitled Game" },
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = if (synopsisText.isBlank()) 2 else 1,
                            lineHeight = 19.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (synopsisText.isNotBlank()) {
                            Text(
                                text = synopsisText,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (ratingMeta.isNotBlank()) {
                            Text(
                                text = ratingMeta,
                                color = colors.textSecondary.copy(alpha = 0.82f),
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LibraryStatusPillButton(
                            kind = KKLibrary.Kind.GAMES,
                            currentStatus = libraryStatus,
                            onStatusSelected = onStatusSelected,
                            compact = true
                        )
                        if (!ownerStatusLabel.isNullOrBlank()) {
                            OwnerStatusSubtlePill(
                                label = ownerStatusLabel,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }
        }

        MediaCardViewMode.Compact -> {
            if (showCompactTitle) {
                Column(
                    modifier = modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onClick),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    ) {
                        val badgePadding = if (maxWidth < 76.dp) 3.dp else 5.dp
                        KurozoraPosterArtwork(
                            title = attrs.title,
                            posterUrl = posterUrl,
                            primaryColor = primaryColor,
                            secondaryColor = secondaryColor,
                            accentColor = accentColor,
                            isBookCover = false,
                            cornerRadius = 16.dp,
                            modifier = Modifier.matchParentSize()
                        )
                        KurozoraPosterRatingBadge(
                            score = score,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(badgePadding)
                        )
                        if (!ownerStatusLabel.isNullOrBlank()) {
                            OwnerStatusPosterBadge(
                                label = ownerStatusLabel,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(badgePadding),
                            )
                        }
                    }
                    Text(
                        text = attrs.title.ifBlank { "Untitled Game" },
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        lineHeight = 15.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clickable(onClick = onClick)
                ) {
                    val badgePadding = if (maxWidth < 76.dp) 3.dp else 5.dp
                    KurozoraPosterArtwork(
                        title = attrs.title,
                        posterUrl = posterUrl,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        accentColor = accentColor,
                        isBookCover = false,
                        cornerRadius = 16.dp,
                        modifier = Modifier.matchParentSize()
                    )
                    KurozoraPosterRatingBadge(
                        score = score,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(badgePadding)
                    )
                    if (!ownerStatusLabel.isNullOrBlank()) {
                        OwnerStatusPosterBadge(
                            label = ownerStatusLabel,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(badgePadding),
                        )
                    }
                }
            }
        }

        MediaCardViewMode.Big -> {
            val resolvedExpected = expectedDateText ?: formatDisplayDate(attrs.publishedAt)
            val metaLine = listOfNotNull(
                attrs.type.name.takeIf { it.isNotBlank() },
                attrs.publicationSeason?.takeIf { it.isNotBlank() } ?: attrs.status.name.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            BoxWithConstraints(
                modifier = modifier
                    .width(220.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
            ) {
                val isUltraCompact = maxWidth < 96.dp
                val isMediumCompact = !isUltraCompact && maxWidth < 132.dp
                val badgePadding = if (maxWidth < 76.dp) 3.dp else 5.dp
                val contentPadding = when {
                    isUltraCompact -> 6.dp
                    isMediumCompact -> 7.dp
                    else -> 10.dp
                }
                val titleFontSize = when {
                    isUltraCompact -> 11.sp
                    isMediumCompact -> 12.sp
                    else -> 15.sp
                }
                val titleLineHeight = when {
                    isUltraCompact -> 13.sp
                    isMediumCompact -> 15.sp
                    else -> 18.sp
                }
                val subtitleFontSize = if (isMediumCompact) 10.sp else 11.sp

                KurozoraPosterArtwork(
                    title = attrs.title,
                    posterUrl = posterUrl,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    accentColor = accentColor,
                    isBookCover = false,
                    cornerRadius = 16.dp,
                    modifier = Modifier.matchParentSize()
                )

                KurozoraPosterRatingBadge(
                    score = score,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(badgePadding)
                )

                if (!ownerStatusLabel.isNullOrBlank()) {
                    OwnerStatusPosterBadge(
                        label = ownerStatusLabel,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(badgePadding),
                    )
                }

                // Smooth dark vertical scrim over bottom portion for crisp legibility on bright game icons
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.68f)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.40f to Color.Black.copy(alpha = 0.56f),
                                1.0f to Color.Black.copy(alpha = 0.90f)
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = contentPadding, vertical = contentPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!isUltraCompact && !topTitle.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .background(Color.Black.copy(alpha = 0.58f))
                                .padding(horizontal = if (isMediumCompact) 6.dp else 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = topTitle,
                                color = colors.tint,
                                fontSize = if (isMediumCompact) 9.sp else 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = attrs.title.ifBlank { "Untitled Game" },
                        color = Color.White,
                        fontSize = titleFontSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        lineHeight = titleLineHeight,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!isUltraCompact) {
                        Spacer(modifier = Modifier.height(if (isMediumCompact) 4.dp else 6.dp))

                        if (onReminderClick != null) {
                            KurozoraReminderPillButton(
                                isReminded = isReminded,
                                onClick = onReminderClick
                            )
                        } else {
                            LibraryStatusPillButton(
                                kind = KKLibrary.Kind.GAMES,
                                currentStatus = libraryStatus,
                                onStatusSelected = onStatusSelected,
                                compact = true
                            )
                        }

                        val footerSubtitle = if (onReminderClick != null && !resolvedExpected.isNullOrBlank()) {
                            "Expected $resolvedExpected"
                        } else {
                            metaLine.takeIf { it.isNotBlank() }
                                ?: ratingMeta.takeIf { it.isNotBlank() }
                                ?: resolvedExpected?.let { "Expected $it" }
                        }
                        if (!isMediumCompact && !footerSubtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = footerSubtitle,
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = subtitleFontSize,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        MediaCardViewMode.Banner -> {
            val metaLine = listOfNotNull(
                attrs.type.name.takeIf { it.isNotBlank() },
                attrs.publicationSeason?.takeIf { it.isNotBlank() } ?: attrs.status.name.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            SdkMediaCardLayout(
                kind = KKLibrary.Kind.GAMES,
                title = attrs.title,
                synopsis = attrs.synopsis.orEmpty(),
                tagline = attrs.tagline.orEmpty(),
                genres = attrs.genres.orEmpty(),
                metaLine = metaLine,
                rank = attrs.stats?.rankGlobal,
                score = score,
                seasonAndYear = attrs.publicationSeason ?: attrs.status.name,
                expectedDateText = expectedDateText ?: formatDisplayDate(attrs.publishedAt),
                posterUrl = posterUrl,
                bannerUrl = bannerUrl,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                accentColor = accentColor,
                isBookCover = false,
                libraryStatus = libraryStatus,
                onStatusSelected = onStatusSelected,
                onClick = onClick,
                modifier = modifier,
                viewMode = viewMode,
                topTitle = topTitle,
                isReminded = isReminded,
                onReminderClick = onReminderClick,
                showCompactTitle = showCompactTitle,
                ownerStatusLabel = ownerStatusLabel,
            )
        }
    }
}
