package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraBannerArtwork
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.episode.Episode

/**
 * `EpisodeCard` rendering directly from `kurozorakit.data.models.episode.Episode`.
 * Transparent `16:9` lockup matching `kurozora-android`'s clean flat layout.
 */
@Composable
fun EpisodeCard(
    episode: Episode,
    isWatched: Boolean,
    onToggleWatched: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val attrs = episode.attributes
    val bannerColor = parseHexColor(
        attrs.banner?.backgroundColor ?: attrs.poster?.backgroundColor,
        Color(0xFF1D4ED8)
    )
    val bannerUrl = attrs.banner.usableImageUrl() ?: attrs.poster.usableImageUrl()
    val ratingAverage = attrs.stats?.ratingAverage ?: 0.0
    val airDate = formatDisplayDate(attrs.startedAt ?: attrs.firstAired, locale)
    val viewsAndDate = listOfNotNull(
        attrs.viewCount.takeIf { it > 0 }?.let { isolateLtr("${formatNumber(it, locale)} views") },
        airDate?.let { isolateLtr(it) }
    ).joinToString(" • ")

    Column(
        modifier = modifier
            .width(300.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        // 16:9 Banner Artwork (clean, only optional FILLER & duration pills)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            KurozoraBannerArtwork(
                title = attrs.title.ifBlank { "Episode ${attrs.number}" },
                bannerUrl = bannerUrl,
                primaryColor = bannerColor,
                secondaryColor = Color(0xFF0F172A),
                cornerRadius = 12.dp,
                fallbackRes = R.drawable.placeholder_episode_banner,
                modifier = Modifier.matchParentSize()
            )

            if (attrs.isFiller) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.episode_filler_badge).uppercase(currentAppLocale()),
                        color = colors.tint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (attrs.duration.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = isolateLtr(attrs.duration),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Season • Episode + Optional Score
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = isolateLtr("S${attrs.seasonNumber} • E${attrs.number}"),
                color = colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            if (ratingAverage > 0.0) {
                Text(
                    text = "·",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = isolateLtr(String.format(locale, "%.1f", ratingAverage)),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Episode Title
        Text(
            text = attrs.title.ifBlank { "Episode ${attrs.number}" },
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            lineHeight = 21.sp,
            overflow = TextOverflow.Ellipsis
        )

        // Show Title
        if (attrs.showTitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = attrs.showTitle,
                color = colors.tint,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Views • Air Date
        if (viewsAndDate.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = viewsAndDate,
                color = colors.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // WATCHED / MARK AS WATCHED Pill Button
        Row(
            modifier = Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(if (isWatched) colors.successGreen else colors.tint)
                .clickable(onClick = onToggleWatched)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            if (isWatched) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = if (isWatched) {
                    stringResource(R.string.episode_watched)
                } else {
                    stringResource(R.string.episode_mark_as_watched)
                },
                color = if (isWatched) Color.White else colors.btnTintedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
