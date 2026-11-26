package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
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
import app.kurozora.ui.components.KurozoraBannerArtwork
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.components.KurozoraPosterRatingBadge
import app.kurozora.ui.components.KurozoraReminderPillButton
import app.kurozora.ui.components.LibraryStatusPillButton
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show

enum class MediaCardViewMode {
    List,
    Compact,
    Big,
    Detailed,
    Banner
}

/**
 * Backward-compatible poster artwork wrapper delegating to clean [KurozoraPosterArtwork]
 * (with authentic over-image 3D book-spine lighting for Manga/Literature and zero badge clutter).
 */
@Composable
fun MediaPosterArtwork(
    title: String,
    originalTitle: String?,
    mediaType: String,
    rank: Int?,
    posterUrl: String?,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    isBookCover: Boolean = false
) {
    KurozoraPosterArtwork(
        title = title,
        posterUrl = posterUrl,
        primaryColor = primaryColor,
        secondaryColor = secondaryColor,
        accentColor = accentColor,
        isBookCover = isBookCover,
        cornerRadius = 8.dp,
        modifier = modifier.aspectRatio(2f / 3f)
    )
}

/**
 * `AnimeCard` rendering directly from `kurozorakit.data.models.show.Show` across all 5
 * transparent-on-background `kurozora-android` lockup variants (`List`, `Compact`, `Big`, `Detailed`, `Banner`).
 */
@Composable
fun AnimeCard(
    show: Show,
    libraryStatus: KKLibrary.Status,
    onStatusSelected: (KKLibrary.Status) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewMode: MediaCardViewMode = MediaCardViewMode.List,
    relationLabel: String? = null,
    topTitle: String? = relationLabel,
    expectedDateText: String? = null,
    isReminded: Boolean = show.attributes.library?.isReminded == true,
    onReminderClick: (() -> Unit)? = null,
    showCompactTitle: Boolean = false,
    ownerStatusLabel: String? = null,
) {
    val attrs = show.attributes
    val primaryColor = parseHexColor(attrs.poster?.backgroundColor ?: attrs.banner?.backgroundColor, Color(0xFF1D4ED8))
    val accentColor = parseHexColor(attrs.poster?.textColor1, Color(0xFFFF9300))
    val metaLine = listOfNotNull(
        attrs.type.name.takeIf { it.isNotBlank() },
        attrs.airSeason?.takeIf { it.isNotBlank() } ?: attrs.status.name.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val resolvedExpected = expectedDateText
        ?: formatDisplayDate(attrs.startedAt ?: attrs.firstAired ?: attrs.nextBroadcastAt)

    SdkMediaCardLayout(
        kind = KKLibrary.Kind.SHOWS,
        title = attrs.title,
        synopsis = attrs.synopsis.orEmpty(),
        tagline = attrs.tagline.orEmpty(),
        genres = attrs.genres.orEmpty(),
        metaLine = metaLine,
        rank = attrs.stats?.rankGlobal,
        score = attrs.stats?.ratingAverage ?: 0.0,
        seasonAndYear = attrs.airSeason ?: attrs.status.name,
        expectedDateText = resolvedExpected,
        posterUrl = attrs.poster.usableImageUrl(),
        bannerUrl = attrs.banner.usableImageUrl(),
        primaryColor = primaryColor,
        secondaryColor = Color(0xFF0F172A),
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

/**
 * `LiteratureCard` rendering directly from `kurozorakit.data.models.literature.Literature` across all 5
 * transparent-on-background `kurozora-android` lockup variants with realistic 3D book-spine cover lighting.
 */
@Composable
fun LiteratureCard(
    literature: Literature,
    libraryStatus: KKLibrary.Status,
    onStatusSelected: (KKLibrary.Status) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewMode: MediaCardViewMode = MediaCardViewMode.List,
    relationLabel: String? = null,
    topTitle: String? = relationLabel,
    expectedDateText: String? = null,
    isReminded: Boolean = literature.attributes.library?.isReminded == true,
    onReminderClick: (() -> Unit)? = null,
    showCompactTitle: Boolean = false,
    ownerStatusLabel: String? = null,
) {
    val attrs = literature.attributes
    val primaryColor = parseHexColor(attrs.poster?.backgroundColor ?: attrs.banner?.backgroundColor, Color(0xFF7F1D1D))
    val accentColor = parseHexColor(attrs.poster?.textColor1, Color(0xFFDC2626))
    val metaLine = listOfNotNull(
        attrs.type.name.takeIf { it.isNotBlank() },
        attrs.publicationSeason?.takeIf { it.isNotBlank() } ?: attrs.status.name.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val resolvedExpected = expectedDateText
        ?: formatDisplayDate(attrs.startedAt ?: attrs.nextPublicationAt)

    SdkMediaCardLayout(
        kind = KKLibrary.Kind.LITERATURES,
        title = attrs.title,
        synopsis = attrs.synopsis.orEmpty(),
        tagline = attrs.tagline.orEmpty(),
        genres = attrs.genres.orEmpty(),
        metaLine = metaLine,
        rank = attrs.stats?.rankGlobal,
        score = attrs.stats?.ratingAverage ?: 0.0,
        seasonAndYear = attrs.publicationSeason ?: attrs.status.name,
        expectedDateText = resolvedExpected,
        posterUrl = attrs.poster.usableImageUrl(),
        bannerUrl = attrs.banner.usableImageUrl(),
        primaryColor = primaryColor,
        secondaryColor = Color(0xFF18181B),
        accentColor = accentColor,
        isBookCover = true,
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

@Composable
internal fun OwnerStatusSubtlePill(
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.bgSecondary.copy(alpha = 0.72f))
            .border(0.5.dp, colors.borderPrimary, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun OwnerStatusPosterBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.68f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SdkMediaCardLayout(
    kind: KKLibrary.Kind,
    title: String,
    synopsis: String,
    tagline: String,
    genres: List<String>,
    metaLine: String,
    rank: Int?,
    score: Double,
    seasonAndYear: String,
    expectedDateText: String?,
    posterUrl: String?,
    bannerUrl: String?,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    isBookCover: Boolean,
    libraryStatus: KKLibrary.Status,
    onStatusSelected: (KKLibrary.Status) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewMode: MediaCardViewMode = MediaCardViewMode.List,
    topTitle: String? = null,
    isReminded: Boolean = false,
    onReminderClick: (() -> Unit)? = null,
    showCompactTitle: Boolean = false,
    ownerStatusLabel: String? = null,
) {
    val colors = LocalKurozoraColors.current
    val resolvedDescription = synopsis.takeIf { it.isNotBlank() }
        ?: genres.take(3).joinToString(", ").takeIf { it.isNotBlank() }
        ?: metaLine

    when (viewMode) {
        MediaCardViewMode.List -> {
            Row(
                modifier = modifier
                    .width(300.dp)
                    .height(160.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight()
                ) {
                    KurozoraPosterArtwork(
                        title = title,
                        posterUrl = posterUrl,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        accentColor = accentColor,
                        isBookCover = isBookCover,
                        cornerRadius = 8.dp,
                        modifier = Modifier.matchParentSize()
                    )
                    KurozoraPosterRatingBadge(
                        score = score,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp)
                ) {
                    if (!topTitle.isNullOrBlank()) {
                        Text(
                            text = topTitle,
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }

                    Text(
                        text = title.ifBlank { "Untitled" },
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        lineHeight = 20.sp,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (resolvedDescription.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = resolvedDescription,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            lineHeight = 16.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LibraryStatusPillButton(
                            kind = kind,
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
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClick),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                    ) {
                        val badgePadding = if (maxWidth < 76.dp) 3.dp else 5.dp
                        KurozoraPosterArtwork(
                            title = title,
                            posterUrl = posterUrl,
                            primaryColor = primaryColor,
                            secondaryColor = secondaryColor,
                            accentColor = accentColor,
                            isBookCover = isBookCover,
                            cornerRadius = 8.dp,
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
                        text = title.ifBlank { "Untitled" },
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
                        .aspectRatio(2f / 3f)
                        .clickable(onClick = onClick)
                ) {
                    val badgePadding = if (maxWidth < 76.dp) 3.dp else 5.dp
                    KurozoraPosterArtwork(
                        title = title,
                        posterUrl = posterUrl,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        accentColor = accentColor,
                        isBookCover = isBookCover,
                        cornerRadius = 8.dp,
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
            BoxWithConstraints(
                modifier = modifier
                    .width(240.dp)
                    .aspectRatio(4f / 5f)
                    .clip(RoundedCornerShape(12.dp))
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
                    else -> 16.sp
                }
                val titleLineHeight = when {
                    isUltraCompact -> 13.sp
                    isMediumCompact -> 15.sp
                    else -> 19.sp
                }
                val subtitleFontSize = if (isMediumCompact) 10.sp else 11.sp

                KurozoraPosterArtwork(
                    title = title,
                    posterUrl = posterUrl,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    accentColor = accentColor,
                    isBookCover = isBookCover,
                    cornerRadius = 12.dp,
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

                // Smooth proportional vertical scrim over bottom portion so white text + button stay 100% legible at 2..5 columns
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.68f)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.42f to Color.Black.copy(alpha = 0.56f),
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
                        text = title.ifBlank { "Untitled" },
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
                                kind = kind,
                                currentStatus = libraryStatus,
                                onStatusSelected = onStatusSelected,
                                compact = true
                            )
                        }

                        val footerSubtitle = if (onReminderClick != null && !expectedDateText.isNullOrBlank()) {
                            "Expected $expectedDateText"
                        } else {
                            metaLine.takeIf { it.isNotBlank() }
                                ?: expectedDateText?.let { "Expected $it" }
                        }
                        if (!footerSubtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(if (isMediumCompact) 3.dp else 4.dp))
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

        MediaCardViewMode.Detailed -> {
            Column(
                modifier = modifier
                    .width(304.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 4.dp)
            ) {
                KurozoraBannerArtwork(
                    title = title,
                    bannerUrl = bannerUrl ?: posterUrl,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    cornerRadius = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(150.dp)
                    ) {
                        KurozoraPosterArtwork(
                            title = title,
                            posterUrl = posterUrl,
                            primaryColor = primaryColor,
                            secondaryColor = secondaryColor,
                            accentColor = accentColor,
                            isBookCover = isBookCover,
                            cornerRadius = 8.dp,
                            modifier = Modifier.matchParentSize()
                        )
                        KurozoraPosterRatingBadge(
                            score = score,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(150.dp)
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = title.ifBlank { "Untitled" },
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            lineHeight = 20.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (resolvedDescription.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = resolvedDescription,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 3,
                                lineHeight = 16.sp,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LibraryStatusPillButton(
                                kind = kind,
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

                val bottomTagline = tagline.takeIf { it.isNotBlank() }
                if (bottomTagline != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = bottomTagline,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        MediaCardViewMode.Banner -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
            ) {
                KurozoraBannerArtwork(
                    title = title,
                    bannerUrl = bannerUrl ?: posterUrl,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                    cornerRadius = 16.dp,
                    modifier = Modifier.matchParentSize()
                )

                // Smooth bottom scrim for crisp title + pill legibility
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.40f to Color.Black.copy(alpha = 0.56f),
                                1.0f to Color.Black.copy(alpha = 0.88f)
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val eyebrow = topTitle?.takeIf { it.isNotBlank() } ?: buildString {
                            if (seasonAndYear.isNotBlank()) append(seasonAndYear.uppercase())
                            if (rank != null && rank in 1..9999) {
                                if (isNotEmpty()) append(" · ")
                                append("RANK #$rank")
                            }
                        }
                        if (eyebrow.isNotBlank()) {
                            Text(
                                text = eyebrow,
                                color = colors.tint,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = title.ifBlank { "Untitled" },
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            lineHeight = 24.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    LibraryStatusPillButton(
                        kind = kind,
                        currentStatus = libraryStatus,
                        onStatusSelected = onStatusSelected,
                        compact = true
                    )
                }
            }
        }
    }
}
